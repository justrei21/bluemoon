package vn.bluemoon;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.entity.Floor;
import vn.bluemoon.apartment.entity.FloorType;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.CollectionPeriod;
import vn.bluemoon.billing.entity.Invoice;
import vn.bluemoon.billing.entity.InvoiceItem;
import vn.bluemoon.billing.entity.InvoiceStatus;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.CollectionPeriodRepository;
import vn.bluemoon.billing.repository.InvoiceItemRepository;
import vn.bluemoon.billing.repository.InvoiceRepository;
import vn.bluemoon.contribution.entity.Contribution;
import vn.bluemoon.contribution.entity.ContributionStatus;
import vn.bluemoon.contribution.entity.ContributionType;
import vn.bluemoon.contribution.entity.ResidentContribution;
import vn.bluemoon.contribution.entity.ResidentContributionStatus;
import vn.bluemoon.contribution.repository.ContributionRepository;
import vn.bluemoon.contribution.repository.ContributionTypeRepository;
import vn.bluemoon.contribution.repository.ResidentContributionRepository;
import vn.bluemoon.fee.entity.FeeRate;
import vn.bluemoon.fee.entity.FeeType;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.repository.FeeRateRepository;
import vn.bluemoon.fee.repository.FeeTypeRepository;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.payment.entity.Payment;
import vn.bluemoon.payment.entity.PaymentMethod;
import vn.bluemoon.payment.entity.PaymentReference;
import vn.bluemoon.payment.repository.PaymentReferenceRepository;
import vn.bluemoon.payment.repository.PaymentRepository;
import vn.bluemoon.support.AbstractIntegrationTest;

@Transactional
class GroupASchemaMappingIT extends AbstractIntegrationTest {

    @Autowired private EntityManager entityManager;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private FeeTypeRepository feeTypeRepository;
    @Autowired private FeeRateRepository feeRateRepository;
    @Autowired private CollectionPeriodRepository collectionPeriodRepository;
    @Autowired private BillRepository billRepository;
    @Autowired private InvoiceRepository invoiceRepository;
    @Autowired private InvoiceItemRepository invoiceItemRepository;
    @Autowired private ContributionTypeRepository contributionTypeRepository;
    @Autowired private ContributionRepository contributionRepository;
    @Autowired private ResidentContributionRepository residentContributionRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private PaymentReferenceRepository paymentReferenceRepository;

    @Test
    void all21EntitiesValidate_andGroupAMappingsGeneratedColumnsAndQueriesWork() {
        // Phase 1 + Phase 2 (Notification, NotificationRecipient, BankTransaction) + Phase 3 (Complaint, PasswordResetOtp).
        assertThat(entityManagerFactory.getMetamodel().getEntities()).hasSize(26);

        Floor floor = getOrCreateFloor(10, FloorType.RESIDENTIAL);
        Apartment apartment = saveApartment(floor, "TST-10-01");
        Household household = saveHousehold(apartment, "TST-HO-10");
        FeeType serviceType = getOrCreateFeeType(FeeTypeCode.SERVICE, "Phi dich vu");
        FeeType parkingType = getOrCreateFeeType(FeeTypeCode.PARKING_MOTORBIKE, "Phi gui xe may");

        FeeRate generalRate = new FeeRate();
        generalRate.setFeeType(serviceType);
        generalRate.setApartmentType(null);
        generalRate.setUnitPrice(new BigDecimal("10000.00"));
        generalRate.setEffectiveFrom(LocalDate.of(2022, 1, 1));
        generalRate = feeRateRepository.save(generalRate);

        CollectionPeriod period = getOrCreatePeriod((short) 2099, (byte) 1, LocalDate.of(2099, 1, 15));

        Bill activeBill = saveBill(
                household, apartment, period, parkingType, null,
                new BigDecimal("140000.00"), BillStatus.UNPAID, "29A1-11111, 29A1-22222", null, null);
        Bill cancelledBill = saveBill(
                household, apartment, period, parkingType, null,
                new BigDecimal("70000.00"), BillStatus.CANCELLED, "29A1-33333",
                "TST cancelled", Instant.now().truncatedTo(ChronoUnit.MICROS));

        Invoice invoice = new Invoice();
        invoice.setHousehold(household);
        invoice.setApartment(apartment);
        invoice.setNumber("TST-INV-001");
        invoice.setTotalAmount(new BigDecimal("140000.00"));
        invoice.setStatus(InvoiceStatus.PAID);
        invoice.setDueDate(LocalDate.of(2099, 1, 15));
        invoice.setApartmentCode("TST-10-01");
        invoice.setHeadName("TST Chu Ho");
        invoice.setPaymentReferenceCode("RFTST000001");
        invoice = invoiceRepository.save(invoice);

        InvoiceItem activeItem = saveInvoiceItem(invoice, activeBill, FeeTypeCode.PARKING_MOTORBIKE, true);
        InvoiceItem inactiveItem = saveInvoiceItem(invoice, cancelledBill, FeeTypeCode.PARKING_MOTORBIKE, false);

        Payment payment = new Payment();
        payment.setInvoice(invoice);
        payment.setAmount(new BigDecimal("140000.00"));
        payment.setMethod(PaymentMethod.CASH);
        payment.setPayerName("TST Chu Ho");
        payment.setPaidAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        payment.setNote("TST cash payment");
        paymentRepository.save(payment);

        PaymentReference reference = new PaymentReference();
        reference.setCode("RFTST000001");
        reference.setInvoice(invoice);
        paymentReferenceRepository.save(reference);

        ContributionType deletedContribType = new ContributionType();
        deletedContribType.setName("TST-Quy Deleted");
        deletedContribType.setDescription("TST desc");
        deletedContribType.setActive(false);
        deletedContribType.setDeleted(true);
        contributionTypeRepository.save(deletedContribType);

        Contribution campaign = new Contribution();
        campaign.setContributionType(deletedContribType);
        campaign.setTitle("TST-Dot Dong Gop");
        campaign.setStartDate(LocalDate.of(2026, 12, 1));
        campaign.setEndDate(LocalDate.of(2026, 12, 31));
        campaign.setTargetAmount(new BigDecimal("5000000.00"));
        campaign.setCurrentAmount(BigDecimal.ZERO);
        campaign.setStatus(ContributionStatus.ACTIVE);
        campaign = contributionRepository.save(campaign);

        ResidentContribution rc = new ResidentContribution();
        rc.setContribution(campaign);
        rc.setHousehold(household);
        rc.setAmount(new BigDecimal("200000.00"));
        rc.setPayerName("TST Chu Ho");
        rc.setStatus(ResidentContributionStatus.PENDING);
        rc.setIdempotencyKey("TST-idem-001");
        residentContributionRepository.save(rc);

        entityManager.flush();
        entityManager.clear();

        CollectionPeriod reloadedPeriod = collectionPeriodRepository.findById(period.getId()).orElseThrow();
        assertThat(reloadedPeriod.getYear()).isEqualTo((short) 2099);
        assertThat(reloadedPeriod.getMonth()).isEqualTo((byte) 1);

        assertThat(feeRateRepository.findById(generalRate.getId()).orElseThrow().getApartmentTypeKey())
                .isEqualTo("ALL");
        assertThat(feeTypeRepository.existsByCode(FeeTypeCode.SERVICE)).isTrue();
        assertThat(contributionTypeRepository.existsByName("TST-Quy Deleted")).isTrue();

        Bill reloadedActiveBill = billRepository.findById(activeBill.getId()).orElseThrow();
        Bill reloadedCancelledBill = billRepository.findById(cancelledBill.getId()).orElseThrow();
        assertThat(reloadedActiveBill.getActiveMarker()).isEqualTo((byte) 1);
        assertThat(reloadedActiveBill.getVehiclePlates()).isEqualTo("29A1-11111, 29A1-22222");
        assertThat(reloadedActiveBill.getAmount()).isEqualByComparingTo("140000.00");
        assertThat(reloadedCancelledBill.getActiveMarker()).isNull();

        assertThat(invoiceItemRepository.findById(activeItem.getId()).orElseThrow().getActiveBillId())
                .isEqualTo(activeBill.getId());
        assertThat(invoiceItemRepository.findById(inactiveItem.getId()).orElseThrow().getActiveBillId())
                .isNull();

        assertThat(billRepository.countNonCancelled(apartment.getId(), period.getId(), parkingType.getId()))
                .isEqualTo(1L);
        assertThat(paymentReferenceRepository.findByCode("RFTST000001")).isPresent();
        assertThat(paymentRepository.findByInvoiceId(invoice.getId())).isPresent();
        assertThat(residentContributionRepository.findByIdempotencyKey("TST-idem-001")).isPresent();
    }

    private Floor getOrCreateFloor(int number, FloorType type) {
        return floorRepository.findByNumber(number).orElseGet(() -> {
            Floor f = new Floor();
            f.setNumber(number);
            f.setType(type);
            return floorRepository.save(f);
        });
    }

    private FeeType getOrCreateFeeType(FeeTypeCode code, String name) {
        return feeTypeRepository.findByCode(code).orElseGet(() -> {
            FeeType ft = new FeeType();
            ft.setCode(code);
            ft.setName(name);
            return feeTypeRepository.save(ft);
        });
    }

    private CollectionPeriod getOrCreatePeriod(short year, byte month, LocalDate dueDate) {
        return collectionPeriodRepository.findByYearAndMonth(year, month).orElseGet(() -> {
            CollectionPeriod cp = new CollectionPeriod();
            cp.setYear(year);
            cp.setMonth(month);
            cp.setDueDate(dueDate);
            return collectionPeriodRepository.save(cp);
        });
    }

    private Apartment saveApartment(Floor floor, String code) {
        Apartment apt = new Apartment();
        apt.setFloor(floor);
        apt.setCode(code);
        apt.setArea(new BigDecimal("75.00"));
        apt.setType(ApartmentType.STANDARD);
        apt.setStatus(ApartmentStatus.OCCUPIED);
        apt.setDeleted(false);
        return apartmentRepository.save(apt);
    }

    private Household saveHousehold(Apartment apt, String code) {
        Household h = new Household();
        h.setApartment(apt);
        h.setCode(code);
        h.setStatus(HouseholdStatus.ACTIVE);
        h.setStartDate(LocalDate.of(2026, 11, 1));
        h.setDeleted(false);
        return householdRepository.save(h);
    }

    private Bill saveBill(
            Household household,
            Apartment apartment,
            CollectionPeriod period,
            FeeType feeType,
            FeeRate feeRate,
            BigDecimal amount,
            BillStatus status,
            String plates,
            String cancelReason,
            Instant cancelledAt) {
        Bill b = new Bill();
        b.setHousehold(household);
        b.setApartment(apartment);
        b.setCollectionPeriod(period);
        b.setFeeType(feeType);
        b.setFeeRate(feeRate);
        b.setAmount(amount);
        b.setStatus(status);
        b.setDueDate(period.getDueDate());
        b.setApartmentCode(apartment.getCode());
        b.setVehicleCount(2);
        b.setVehiclePlates(plates);
        b.setCancelReason(cancelReason);
        b.setCancelledAt(cancelledAt);
        return billRepository.save(b);
    }

    private InvoiceItem saveInvoiceItem(Invoice invoice, Bill bill, FeeTypeCode code, boolean active) {
        InvoiceItem item = new InvoiceItem();
        item.setInvoice(invoice);
        item.setBill(bill);
        item.setFeeTypeCode(code);
        item.setAmount(bill.getAmount());
        item.setVehicleCount(bill.getVehicleCount());
        item.setActive(active);
        return invoiceItemRepository.save(item);
    }
}
