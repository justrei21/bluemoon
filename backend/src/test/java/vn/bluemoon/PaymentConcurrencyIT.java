package vn.bluemoon;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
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
 * Concurrency integration tests for A2-02.
 * Covers Tiêu chí #6: 2 request thu đồng thời chỉ 1 thành công và 1 nhận 409.
 */
class PaymentConcurrencyIT extends AbstractIntegrationTest {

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

    private static final Long ACTOR_ID = 99998L;

    // ----------------------------------------------------------------
    // Tiêu chí #6 — 2 concurrent mark-paid: exactly 1 succeeds, 1 gets 409
    // ----------------------------------------------------------------
    @Test
    void markInvoicePaid_concurrent_onlyOneSucceedsAndOtherGets409() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        // Setup fixtures and create an invoice
        Fixtures f = tx.execute(s -> setupFixtures());
        assertThat(f).isNotNull();

        InvoiceCreateRequest createReq = new InvoiceCreateRequest(
                f.householdId, List.of(f.bill1Id, f.bill2Id));
        InvoiceResponse invoice = invoiceService.createInvoice(createReq, ACTOR_ID);
        f.invoiceId = invoice.id();

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);

            AtomicInteger successCount = new AtomicInteger(0);
            AtomicInteger conflictCount = new AtomicInteger(0);

            MarkPaidRequest payReq = new MarkPaidRequest("Concurrent Payer", PaymentMethod.CASH, null);

            Future<Void> future1 = executor.submit(() -> {
                ready.countDown();
                assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
                try {
                    paymentService.markInvoicePaid(invoice.id(), payReq, ACTOR_ID);
                    successCount.incrementAndGet();
                } catch (ConflictException e) {
                    conflictCount.incrementAndGet();
                }
                return null;
            });

            Future<Void> future2 = executor.submit(() -> {
                ready.countDown();
                assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
                try {
                    paymentService.markInvoicePaid(invoice.id(), payReq, ACTOR_ID);
                    successCount.incrementAndGet();
                } catch (ConflictException e) {
                    conflictCount.incrementAndGet();
                }
                return null;
            });

            // Both threads are ready — fire simultaneously
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            future1.get(15, TimeUnit.SECONDS);
            future2.get(15, TimeUnit.SECONDS);

            // Exactly one must succeed; the other must get a conflict
            assertThat(successCount.get())
                    .as("Exactly one payment attempt must succeed")
                    .isEqualTo(1);
            assertThat(conflictCount.get())
                    .as("The other attempt must receive a 409 ConflictException")
                    .isEqualTo(1);

            // Invoice must be PAID in DB
            var dbInvoice = invoiceRepository.findById(invoice.id()).orElseThrow();
            assertThat(dbInvoice.getStatus()).isEqualTo(InvoiceStatus.PAID);

            // All Bills must be PAID
            assertThat(billRepository.findById(f.bill1Id).orElseThrow().getStatus()).isEqualTo(BillStatus.PAID);
            assertThat(billRepository.findById(f.bill2Id).orElseThrow().getStatus()).isEqualTo(BillStatus.PAID);

            // Exactly one Payment record must exist
            assertThat(paymentRepository.findByInvoiceId(invoice.id())).isPresent();

        } finally {
            executor.shutdownNow();
            tx.executeWithoutResult(s -> cleanupFixtures(f));
        }
    }

    // ----------------------------------------------------------------
    // Test: 2 concurrent attempts to pay the same standalone Bill
    // ----------------------------------------------------------------
    @Test
    void markBillPaid_concurrent_onlyOneSucceeds() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Fixtures f = tx.execute(s -> setupFixtures());
        assertThat(f).isNotNull();

        // Use bill1 as standalone (no invoice)
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);

            AtomicInteger successCount = new AtomicInteger(0);
            AtomicInteger conflictCount = new AtomicInteger(0);

            MarkPaidRequest payReq = new MarkPaidRequest("Concurrent Payer", PaymentMethod.CASH, null);

            Future<Void> future1 = executor.submit(() -> {
                ready.countDown();
                assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
                try {
                    paymentService.markBillPaid(f.bill1Id, payReq, ACTOR_ID);
                    successCount.incrementAndGet();
                } catch (ConflictException e) {
                    conflictCount.incrementAndGet();
                }
                return null;
            });

            Future<Void> future2 = executor.submit(() -> {
                ready.countDown();
                assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
                try {
                    paymentService.markBillPaid(f.bill1Id, payReq, ACTOR_ID);
                    successCount.incrementAndGet();
                } catch (ConflictException e) {
                    conflictCount.incrementAndGet();
                }
                return null;
            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            future1.get(15, TimeUnit.SECONDS);
            future2.get(15, TimeUnit.SECONDS);

            assertThat(successCount.get()).as("Only one payment must succeed").isEqualTo(1);
            assertThat(conflictCount.get()).as("The other must get 409").isEqualTo(1);

            assertThat(billRepository.findById(f.bill1Id).orElseThrow().getStatus()).isEqualTo(BillStatus.PAID);
            assertThat(paymentRepository.existsByBillId(f.bill1Id)).isTrue();

        } finally {
            executor.shutdownNow();
            tx.executeWithoutResult(s -> cleanupFixtures(f));
        }
    }

    // ================================================================
    // Fixture helpers
    // ================================================================

    private Fixtures setupFixtures() {
        Long createdFloorId = null;
        Floor floor = floorRepository.findByNumber(14).orElse(null);
        if (floor == null) {
            Floor fl = new Floor();
            fl.setNumber(14);
            fl.setType(FloorType.RESIDENTIAL);
            floor = floorRepository.save(fl);
            createdFloorId = floor.getId();
        }

        Apartment apt = new Apartment();
        apt.setFloor(floor);
        apt.setCode("PCY-01");
        apt.setArea(new BigDecimal("80.00"));
        apt.setType(ApartmentType.STANDARD);
        apt.setStatus(ApartmentStatus.OCCUPIED);
        apt.setDeleted(false);
        apt = apartmentRepository.save(apt);

        Household household = new Household();
        household.setApartment(apt);
        household.setCode("HO-PCY-01");
        household.setStatus(HouseholdStatus.ACTIVE);
        household.setStartDate(LocalDate.of(2026, 11, 1));
        household.setDeleted(false);
        household = householdRepository.save(household);

        List<Long> createdFeeTypeIds = new ArrayList<>();
        FeeType electricity = getOrCreateFeeType(FeeTypeCode.ELECTRICITY, "Dien PCY", createdFeeTypeIds);
        FeeType water = getOrCreateFeeType(FeeTypeCode.WATER, "Nuoc PCY", createdFeeTypeIds);

        Long createdPeriodId = null;
        CollectionPeriod period = collectionPeriodRepository.findByYearAndMonth((short) 2094, (byte) 1).orElse(null);
        if (period == null) {
            CollectionPeriod cp = new CollectionPeriod();
            cp.setYear((short) 2094);
            cp.setMonth((byte) 1);
            cp.setDueDate(LocalDate.of(2094, 1, 15));
            period = collectionPeriodRepository.save(cp);
            createdPeriodId = period.getId();
        }

        Bill bill1 = saveBill(household, apt, period, electricity, new BigDecimal("500000.00"));
        Bill bill2 = saveBill(household, apt, period, water, new BigDecimal("150000.00"));

        return new Fixtures(bill1.getId(), bill2.getId(), household.getId(), apt.getId(),
                createdPeriodId, createdFeeTypeIds, createdFloorId, null);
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
        if (f.invoiceId != null) {
            paymentRepository.findByInvoiceId(f.invoiceId).ifPresent(paymentRepository::delete);
            paymentReferenceRepository.findByInvoiceId(f.invoiceId)
                    .ifPresent(paymentReferenceRepository::delete);
            invoiceItemRepository.findAllByInvoiceIdOrderByIdAsc(f.invoiceId)
                    .forEach(invoiceItemRepository::delete);
            invoiceRepository.deleteById(f.invoiceId);
        }
        // Cleanup bill payments
        paymentRepository.findByBillId(f.bill1Id).ifPresent(paymentRepository::delete);
        paymentRepository.findByBillId(f.bill2Id).ifPresent(paymentRepository::delete);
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

        Fixtures(Long b1, Long b2, Long hh, Long apt, Long period,
                 List<Long> feeTypeIds, Long floorId, Long invId) {
            bill1Id = b1; bill2Id = b2; householdId = hh; apartmentId = apt;
            createdPeriodId = period; createdFeeTypeIds = feeTypeIds;
            createdFloorId = floorId; invoiceId = invId;
        }
    }
}
