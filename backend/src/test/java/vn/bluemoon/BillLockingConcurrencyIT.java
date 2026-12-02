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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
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
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.CollectionPeriodRepository;
import vn.bluemoon.fee.entity.FeeType;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.repository.FeeTypeRepository;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.support.AbstractIntegrationTest;

class BillLockingConcurrencyIT extends AbstractIntegrationTest {

    private static final long HOLD_MILLIS = 250L;

    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private FeeTypeRepository feeTypeRepository;
    @Autowired private CollectionPeriodRepository collectionPeriodRepository;
    @Autowired private BillRepository billRepository;

    @Test
    void findAllByIdInForUpdateOrderByIdAsc_serializesReversedIdListsWithoutDeadlock() throws Exception {
        TransactionTemplate writeTx = new TransactionTemplate(transactionManager);
        TransactionTemplate lockTx = new TransactionTemplate(transactionManager);
        lockTx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);

        CreatedFixtures fixtures = writeTx.execute(status -> setupFixtures());
        assertThat(fixtures).isNotNull();

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            long overallStartNanos = System.nanoTime();

            Future<LockAttemptResult> future1 = executor.submit(() -> runLockAttempt(
                    lockTx,
                    List.of(fixtures.bill1Id, fixtures.bill2Id),
                    fixtures.bill1Id,
                    fixtures.bill2Id,
                    ready,
                    start));
            Future<LockAttemptResult> future2 = executor.submit(() -> runLockAttempt(
                    lockTx,
                    List.of(fixtures.bill2Id, fixtures.bill1Id),
                    fixtures.bill1Id,
                    fixtures.bill2Id,
                    ready,
                    start));

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            LockAttemptResult result1 = future1.get(10, TimeUnit.SECONDS);
            LockAttemptResult result2 = future2.get(10, TimeUnit.SECONDS);
            long totalElapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - overallStartNanos);

            assertThat(result1.lockedIds()).containsExactly(fixtures.bill1Id, fixtures.bill2Id);
            assertThat(result2.lockedIds()).containsExactly(fixtures.bill1Id, fixtures.bill2Id);

            long completionGapMillis = Math.abs(
                    TimeUnit.NANOSECONDS.toMillis(result1.completedAtNanos() - result2.completedAtNanos()));
            assertThat(completionGapMillis).isGreaterThanOrEqualTo(200L);
            assertThat(totalElapsedMillis).isGreaterThanOrEqualTo(450L);
        } finally {
            executor.shutdownNow();
            writeTx.executeWithoutResult(status -> cleanupFixtures(fixtures));
        }
    }

    private LockAttemptResult runLockAttempt(
            TransactionTemplate lockTx,
            List<Long> inputIds,
            Long expectedFirstId,
            Long expectedSecondId,
            CountDownLatch ready,
            CountDownLatch start) throws Exception {
        ready.countDown();
        assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();

        return lockTx.execute(status -> {
            List<Bill> locked = billRepository.findAllByIdInForUpdateOrderByIdAsc(inputIds);
            assertThat(locked).extracting(Bill::getId).containsExactly(expectedFirstId, expectedSecondId);
            try {
                Thread.sleep(HOLD_MILLIS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(ex);
            }
            return new LockAttemptResult(
                    locked.stream().map(Bill::getId).toList(),
                    System.nanoTime());
        });
    }

    private CreatedFixtures setupFixtures() {
        Long createdFloorId = null;
        Floor floor = floorRepository.findByNumber(11).orElse(null);
        if (floor == null) {
            Floor f = new Floor();
            f.setNumber(11);
            f.setType(FloorType.RESIDENTIAL);
            floor = floorRepository.save(f);
            createdFloorId = floor.getId();
        }

        Apartment apt = new Apartment();
        apt.setFloor(floor);
        apt.setCode("TST-11-01");
        apt.setArea(new BigDecimal("80.00"));
        apt.setType(ApartmentType.STANDARD);
        apt.setStatus(ApartmentStatus.OCCUPIED);
        apt.setDeleted(false);
        apt = apartmentRepository.save(apt);

        Household household = new Household();
        household.setApartment(apt);
        household.setCode("TST-HO-LOCK");
        household.setStatus(HouseholdStatus.ACTIVE);
        household.setStartDate(LocalDate.of(2026, 11, 1));
        household.setDeleted(false);
        household = householdRepository.save(household);

        List<Long> createdFeeTypeIds = new ArrayList<>();
        FeeType electricity = getOrCreateFeeType(FeeTypeCode.ELECTRICITY, "Tien dien", createdFeeTypeIds);
        FeeType water = getOrCreateFeeType(FeeTypeCode.WATER, "Tien nuoc", createdFeeTypeIds);

        Long createdPeriodId = null;
        CollectionPeriod period = collectionPeriodRepository.findByYearAndMonth((short) 2099, (byte) 2).orElse(null);
        if (period == null) {
            CollectionPeriod cp = new CollectionPeriod();
            cp.setYear((short) 2099);
            cp.setMonth((byte) 2);
            cp.setDueDate(LocalDate.of(2099, 2, 15));
            period = collectionPeriodRepository.save(cp);
            createdPeriodId = period.getId();
        }

        Bill bill1 = saveBill(household, apt, period, electricity, new BigDecimal("350000.00"));
        Bill bill2 = saveBill(household, apt, period, water, new BigDecimal("120000.00"));

        return new CreatedFixtures(
                bill1.getId(),
                bill2.getId(),
                household.getId(),
                apt.getId(),
                createdPeriodId,
                createdFeeTypeIds,
                createdFloorId);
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

    private Bill saveBill(
            Household household, Apartment apt, CollectionPeriod period, FeeType feeType, BigDecimal amount) {
        Bill b = new Bill();
        b.setHousehold(household);
        b.setApartment(apt);
        b.setCollectionPeriod(period);
        b.setFeeType(feeType);
        b.setAmount(amount);
        b.setStatus(BillStatus.UNPAID);
        b.setDueDate(period.getDueDate());
        b.setApartmentCode(apt.getCode());
        return billRepository.save(b);
    }

    private void cleanupFixtures(CreatedFixtures fixtures) {
        billRepository.deleteAllById(List.of(fixtures.bill1Id, fixtures.bill2Id));
        householdRepository.deleteById(fixtures.householdId);
        apartmentRepository.deleteById(fixtures.apartmentId);
        if (fixtures.createdPeriodId != null) {
            collectionPeriodRepository.deleteById(fixtures.createdPeriodId);
        }
        if (!fixtures.createdFeeTypeIds.isEmpty()) {
            feeTypeRepository.deleteAllById(fixtures.createdFeeTypeIds);
        }
        if (fixtures.createdFloorId != null) {
            floorRepository.deleteById(fixtures.createdFloorId);
        }
    }

    private record LockAttemptResult(List<Long> lockedIds, long completedAtNanos) {
    }

    private record CreatedFixtures(
            Long bill1Id,
            Long bill2Id,
            Long householdId,
            Long apartmentId,
            Long createdPeriodId,
            List<Long> createdFeeTypeIds,
            Long createdFloorId) {
    }
}
