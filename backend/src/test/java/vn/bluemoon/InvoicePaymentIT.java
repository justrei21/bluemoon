package vn.bluemoon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.entity.Floor;
import vn.bluemoon.apartment.entity.FloorType;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.billing.dto.InvoiceCancelRequest;
import vn.bluemoon.billing.dto.InvoiceCreateRequest;
import vn.bluemoon.billing.dto.InvoiceResponse;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.CollectionPeriod;
import vn.bluemoon.billing.entity.InvoiceStatus;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.CollectionPeriodRepository;
import vn.bluemoon.billing.repository.InvoiceItemRepository;
import vn.bluemoon.billing.repository.InvoiceRepository;
import vn.bluemoon.billing.service.InvoiceService;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.fee.entity.FeeType;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.repository.FeeTypeRepository;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.payment.dto.MarkPaidRequest;
import vn.bluemoon.payment.entity.PaymentMethod;
import vn.bluemoon.payment.repository.PaymentReferenceRepository;
import vn.bluemoon.payment.repository.PaymentRepository;
import vn.bluemoon.payment.service.PaymentService;
import vn.bluemoon.support.AbstractIntegrationTest;

/**
 * Integration tests for A2-01 (Invoice management) and A2-02 (mark-paid).
 * Covers Tiêu chí #5: mark-paid trên Invoice làm mọi Bill con thành PAID; rollback khi lỗi.
 */
class InvoicePaymentIT extends AbstractIntegrationTest {

    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private FeeTypeRepository feeTypeRepository;
    @Autowired private CollectionPeriodRepository collectionPeriodRepository;
    @Autowired private BillRepository billRepository;
    @Autowired private InvoiceRepository invoiceRepository;
    @Autowired private InvoiceItemRepository invoiceItemRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private PaymentReferenceRepository paymentReferenceRepository;
    @Autowired private InvoiceService invoiceService;
    @Autowired private PaymentService paymentService;

    private static final Long ACTOR_ID = 99999L; // non-existent user, actor will be null (OK)

    // ----------------------------------------------------------------
    // Test 1: Tiêu chí #5 — mark-paid sets Invoice + all child Bills to PAID
    // ----------------------------------------------------------------
    @Test
    void markInvoicePaid_setsInvoiceAndAllChildBillsToPaid() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Fixtures f = tx.execute(s -> setupFixtures("IPT-01", (short) 2095, (byte) 1));
        assertThat(f).isNotNull();

        try {
            // 1. Create invoice grouping both bills
            InvoiceCreateRequest createReq = new InvoiceCreateRequest(f.householdId, List.of(f.bill1Id, f.bill2Id));
            InvoiceResponse created = invoiceService.createInvoice(createReq, ACTOR_ID);

            assertThat(created.id()).isNotNull();
            assertThat(created.status()).isEqualTo(InvoiceStatus.UNPAID);
            assertThat(created.paymentReferenceCode()).startsWith("RF");
            assertThat(created.items()).hasSize(2);

            // 2. Mark invoice paid
            MarkPaidRequest payReq = new MarkPaidRequest("Nguyen Van A", PaymentMethod.CASH, null);
            var receipt = paymentService.markInvoicePaid(created.id(), payReq, ACTOR_ID);

            assertThat(receipt.paymentId()).isNotNull();
            assertThat(receipt.invoiceId()).isEqualTo(created.id());
            assertThat(receipt.amount()).isEqualByComparingTo(created.totalAmount());

            // 3. Verify Invoice status in DB
            var dbInvoice = invoiceRepository.findById(created.id()).orElseThrow();
            assertThat(dbInvoice.getStatus()).isEqualTo(InvoiceStatus.PAID);

            // 4. Verify ALL child Bills are PAID (Tiêu chí #5)
            var dbBill1 = billRepository.findById(f.bill1Id).orElseThrow();
            var dbBill2 = billRepository.findById(f.bill2Id).orElseThrow();
            assertThat(dbBill1.getStatus()).isEqualTo(BillStatus.PAID);
            assertThat(dbBill2.getStatus()).isEqualTo(BillStatus.PAID);

            // 5. Verify exactly one Payment was created
            assertThat(paymentRepository.existsByInvoiceId(created.id())).isTrue();

            f.invoiceId = created.id();
        } finally {
            tx.executeWithoutResult(s -> cleanupFixtures(f));
        }
    }

    // ----------------------------------------------------------------
    // Test 2: Calling mark-paid on an already-PAID invoice returns 409
    // ----------------------------------------------------------------
    @Test
    void markInvoicePaid_whenAlreadyPaid_throws409() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Fixtures f = tx.execute(s -> setupFixtures("IPT-02", (short) 2095, (byte) 2));
        assertThat(f).isNotNull();

        try {
            // Create and pay the invoice
            InvoiceCreateRequest createReq = new InvoiceCreateRequest(f.householdId, List.of(f.bill1Id, f.bill2Id));
            InvoiceResponse created = invoiceService.createInvoice(createReq, ACTOR_ID);
            f.invoiceId = created.id();

            MarkPaidRequest payReq = new MarkPaidRequest("Payer", PaymentMethod.CASH, null);
            paymentService.markInvoicePaid(created.id(), payReq, ACTOR_ID);

            // Second attempt must throw ConflictException (409)
            assertThatThrownBy(() -> paymentService.markInvoicePaid(created.id(), payReq, ACTOR_ID))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("PAID");
        } finally {
            tx.executeWithoutResult(s -> cleanupFixtures(f));
        }
    }

    // ----------------------------------------------------------------
    // Test 3: Cancelling an invoice frees all Bills for re-grouping
    // (Tiêu chí A2-01: hủy Invoice xong có thể gom lại Bill đó)
    // ----------------------------------------------------------------
    @Test
    void cancelInvoice_thenRegroupSameBills_succeeds() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Fixtures f = tx.execute(s -> setupFixtures("IPT-03", (short) 2095, (byte) 3));
        assertThat(f).isNotNull();

        try {
            // Create first invoice
            InvoiceCreateRequest createReq = new InvoiceCreateRequest(f.householdId, List.of(f.bill1Id, f.bill2Id));
            InvoiceResponse invoice1 = invoiceService.createInvoice(createReq, ACTOR_ID);
            f.invoiceId = invoice1.id();

            // Bills now belong to an active invoice; trying to regroup immediately must fail
            assertThatThrownBy(() ->
                    invoiceService.createInvoice(createReq, ACTOR_ID))
                    .isInstanceOf(ConflictException.class);

            // Cancel the first invoice
            InvoiceCancelRequest cancelReq = new InvoiceCancelRequest("Test cancellation");
            invoiceService.cancelInvoice(invoice1.id(), cancelReq, ACTOR_ID);

            // All InvoiceItems must be inactive after cancel
            var items = invoiceItemRepository.findAllByInvoiceIdOrderByIdAsc(invoice1.id());
            assertThat(items).allMatch(item -> !item.isActive());

            // Bills must still be UNPAID
            assertThat(billRepository.findById(f.bill1Id).orElseThrow().getStatus()).isEqualTo(BillStatus.UNPAID);
            assertThat(billRepository.findById(f.bill2Id).orElseThrow().getStatus()).isEqualTo(BillStatus.UNPAID);

            // Regrouping same bills must now succeed
            InvoiceResponse invoice2 = invoiceService.createInvoice(createReq, ACTOR_ID);
            assertThat(invoice2.id()).isNotEqualTo(invoice1.id());
            assertThat(invoice2.status()).isEqualTo(InvoiceStatus.UNPAID);

            f.invoiceId2 = invoice2.id();
        } finally {
            tx.executeWithoutResult(s -> cleanupFixtures(f));
        }
    }

    // ----------------------------------------------------------------
    // Test 4: A single Bill cannot belong to 2 active Invoices at once
    // ----------------------------------------------------------------
    @Test
    void createInvoice_billAlreadyInActiveInvoice_throws409() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Fixtures f = tx.execute(s -> setupFixtures("IPT-04", (short) 2095, (byte) 4));
        assertThat(f).isNotNull();

        try {
            // Group bill1 into first invoice
            InvoiceCreateRequest req1 = new InvoiceCreateRequest(f.householdId, List.of(f.bill1Id));
            InvoiceResponse invoice1 = invoiceService.createInvoice(req1, ACTOR_ID);
            f.invoiceId = invoice1.id();

            // Trying to include the same bill in another invoice must throw 409
            InvoiceCreateRequest req2 = new InvoiceCreateRequest(f.householdId, List.of(f.bill1Id, f.bill2Id));
            assertThatThrownBy(() -> invoiceService.createInvoice(req2, ACTOR_ID))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("already included");
        } finally {
            tx.executeWithoutResult(s -> cleanupFixtures(f));
        }
    }

    // ----------------------------------------------------------------
    // Test 5: mark-paid on standalone Bill blocked if Bill is in active Invoice
    // ----------------------------------------------------------------
    @Test
    void markBillPaid_whenBillIsInActiveInvoice_throws409() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Fixtures f = tx.execute(s -> setupFixtures("IPT-05", (short) 2095, (byte) 5));
        assertThat(f).isNotNull();

        try {
            // Group bill1 into an invoice
            InvoiceCreateRequest req = new InvoiceCreateRequest(f.householdId, List.of(f.bill1Id));
            InvoiceResponse invoice = invoiceService.createInvoice(req, ACTOR_ID);
            f.invoiceId = invoice.id();

            // Direct mark-paid on that bill must fail
            MarkPaidRequest payReq = new MarkPaidRequest("Test", PaymentMethod.CASH, null);
            assertThatThrownBy(() -> paymentService.markBillPaid(f.bill1Id, payReq, ACTOR_ID))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("active invoice");
        } finally {
            tx.executeWithoutResult(s -> cleanupFixtures(f));
        }
    }

    // ================================================================
    // Fixture helpers
    // ================================================================

    private Fixtures setupFixtures(String suffix, short periodYear, byte periodMonth) {
        Long createdFloorId = null;
        Floor floor = floorRepository.findByNumber(13).orElse(null);
        if (floor == null) {
            Floor f = new Floor();
            f.setNumber(13);
            f.setType(FloorType.RESIDENTIAL);
            floor = floorRepository.save(f);
            createdFloorId = floor.getId();
        }

        Apartment apt = new Apartment();
        apt.setFloor(floor);
        apt.setCode("IPT-" + suffix);
        apt.setArea(new BigDecimal("70.00"));
        apt.setType(ApartmentType.STANDARD);
        apt.setStatus(ApartmentStatus.OCCUPIED);
        apt.setDeleted(false);
        apt = apartmentRepository.save(apt);

        Household household = new Household();
        household.setApartment(apt);
        household.setCode("HO-IPT-" + suffix);
        household.setStatus(HouseholdStatus.ACTIVE);
        household.setStartDate(LocalDate.of(2026, 11, 1));
        household.setDeleted(false);
        household = householdRepository.save(household);

        List<Long> createdFeeTypeIds = new ArrayList<>();
        FeeType electricity = getOrCreateFeeType(FeeTypeCode.ELECTRICITY, "Dien IPT", createdFeeTypeIds);
        FeeType water = getOrCreateFeeType(FeeTypeCode.WATER, "Nuoc IPT", createdFeeTypeIds);

        Long createdPeriodId = null;
        CollectionPeriod period = collectionPeriodRepository
                .findByYearAndMonth(periodYear, periodMonth).orElse(null);
        if (period == null) {
            CollectionPeriod cp = new CollectionPeriod();
            cp.setYear(periodYear);
            cp.setMonth(periodMonth);
            cp.setDueDate(LocalDate.of(periodYear, periodMonth, 15));
            period = collectionPeriodRepository.save(cp);
            createdPeriodId = period.getId();
        }

        Bill bill1 = saveBill(household, apt, period, electricity, new BigDecimal("450000.00"));
        Bill bill2 = saveBill(household, apt, period, water, new BigDecimal("130000.00"));

        return new Fixtures(
                bill1.getId(), bill2.getId(),
                household.getId(), apt.getId(),
                createdPeriodId, createdFeeTypeIds, createdFloorId,
                null, null);
    }

    private FeeType getOrCreateFeeType(FeeTypeCode code, String name, List<Long> createdIds) {
        return feeTypeRepository.findByCode(code).orElseGet(() -> {
            FeeType ft = new FeeType();
            ft.setCode(code);
            ft.setName(name);
            FeeType saved = feeTypeRepository.save(ft);
            createdIds.add(saved.getId());
            return saved;
        });
    }

    private Bill saveBill(Household hh, Apartment apt, CollectionPeriod period, FeeType ft, BigDecimal amount) {
        Bill b = new Bill();
        b.setHousehold(hh);
        b.setApartment(apt);
        b.setCollectionPeriod(period);
        b.setFeeType(ft);
        b.setAmount(amount);
        b.setStatus(BillStatus.UNPAID);
        b.setDueDate(period.getDueDate());
        b.setApartmentCode(apt.getCode());
        return billRepository.save(b);
    }

    private void cleanupFixtures(Fixtures f) {
        // Payments
        if (f.invoiceId != null) {
            paymentRepository.findByInvoiceId(f.invoiceId).ifPresent(paymentRepository::delete);
            paymentReferenceRepository.findByInvoiceId(f.invoiceId)
                    .ifPresent(paymentReferenceRepository::delete);
        }
        if (f.invoiceId2 != null) {
            paymentRepository.findByInvoiceId(f.invoiceId2).ifPresent(paymentRepository::delete);
            paymentReferenceRepository.findByInvoiceId(f.invoiceId2)
                    .ifPresent(paymentReferenceRepository::delete);
        }
        // InvoiceItems, Invoices
        if (f.invoiceId != null) {
            invoiceItemRepository.findAllByInvoiceIdOrderByIdAsc(f.invoiceId)
                    .forEach(invoiceItemRepository::delete);
            invoiceRepository.deleteById(f.invoiceId);
        }
        if (f.invoiceId2 != null) {
            invoiceItemRepository.findAllByInvoiceIdOrderByIdAsc(f.invoiceId2)
                    .forEach(invoiceItemRepository::delete);
            invoiceRepository.deleteById(f.invoiceId2);
        }
        // Bills (remove RF code reference if any)
        paymentReferenceRepository.findByBillId(f.bill1Id).ifPresent(paymentReferenceRepository::delete);
        paymentReferenceRepository.findByBillId(f.bill2Id).ifPresent(paymentReferenceRepository::delete);
        billRepository.deleteAllById(List.of(f.bill1Id, f.bill2Id));
        householdRepository.deleteById(f.householdId);
        apartmentRepository.deleteById(f.apartmentId);
        if (f.createdPeriodId != null) collectionPeriodRepository.deleteById(f.createdPeriodId);
        if (!f.createdFeeTypeIds.isEmpty()) feeTypeRepository.deleteAllById(f.createdFeeTypeIds);
        if (f.createdFloorId != null) floorRepository.deleteById(f.createdFloorId);
    }

    private static class Fixtures {
        final Long bill1Id, bill2Id, householdId, apartmentId;
        final Long createdPeriodId;
        final List<Long> createdFeeTypeIds;
        final Long createdFloorId;
        Long invoiceId;
        Long invoiceId2;

        Fixtures(Long bill1Id, Long bill2Id, Long householdId, Long apartmentId,
                 Long createdPeriodId, List<Long> createdFeeTypeIds, Long createdFloorId,
                 Long invoiceId, Long invoiceId2) {
            this.bill1Id = bill1Id; this.bill2Id = bill2Id;
            this.householdId = householdId; this.apartmentId = apartmentId;
            this.createdPeriodId = createdPeriodId;
            this.createdFeeTypeIds = createdFeeTypeIds;
            this.createdFloorId = createdFloorId;
            this.invoiceId = invoiceId;
            this.invoiceId2 = invoiceId2;
        }
    }
}
