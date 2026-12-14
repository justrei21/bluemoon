package vn.bluemoon.sepay;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.billing.dto.InvoiceCreateRequest;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.CollectionPeriod;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.CollectionPeriodRepository;
import vn.bluemoon.billing.service.InvoiceService;
import vn.bluemoon.contribution.entity.Contribution;
import vn.bluemoon.contribution.entity.ContributionStatus;
import vn.bluemoon.contribution.entity.ContributionType;
import vn.bluemoon.contribution.repository.ContributionRepository;
import vn.bluemoon.contribution.repository.ContributionTypeRepository;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.repository.FeeTypeRepository;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.payment.service.PaymentReferenceService;
import vn.bluemoon.resident.entity.Gender;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.dto.PortalContext;
import vn.bluemoon.user.entity.UserRole;

/**
 * Per-test SePay fixture: one household with an invoice (bills A+B, 500,000), a standalone
 * bill C (70,000) with an RF code, and an ACTIVE contribution campaign. Cleaned up after each test.
 */
abstract class AbstractSePayIT extends AbstractIntegrationTest {

    protected static final String RECEIVING_ACCOUNT = "0000000000";
    /** SePay ids used by these tests start with this value so cleanup can find them. */
    protected static final long TX_ID_BASE = 9_900_000_000L;
    private static final String PREFIX = "TST-SPY-";
    private static final String USER_PREFIX = "TST-spy-user-";

    @Autowired protected PlatformTransactionManager transactionManager;
    @Autowired protected JdbcTemplate jdbcTemplate;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private ResidentRepository residentRepository;
    @Autowired private FeeTypeRepository feeTypeRepository;
    @Autowired private CollectionPeriodRepository collectionPeriodRepository;
    @Autowired private BillRepository billRepository;
    @Autowired private InvoiceService invoiceService;
    @Autowired private ContributionTypeRepository contributionTypeRepository;
    @Autowired private ContributionRepository contributionRepository;
    @Autowired private PaymentReferenceService paymentReferenceService;
    @Autowired private JwtService jwtService;

    protected Long adminUserId;
    protected Long householdId;
    protected Long residentId;
    protected Long apartmentId;
    protected Long invoiceId;
    protected String invoiceRf;
    protected Long billInInvoiceId;
    protected String billInInvoiceRf;
    protected Long standaloneBillId;
    protected String standaloneBillRf;
    protected Long campaignId;

    private Long periodId;
    private Long contributionTypeId;
    private final List<Long> extraHouseholdIds = new ArrayList<>();

    @BeforeEach
    void createSePayFixture() {
        adminUserId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE role = 'ADMIN' ORDER BY id LIMIT 1", Long.class);
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(s -> {
            Household household = createHousehold();
            householdId = household.getId();
            apartmentId = household.getApartment().getId();
            residentId = createResident(household).getId();
            periodId = createPeriod().getId();

            Bill a = createBill(household, FeeTypeCode.SERVICE, "300000.00");
            Bill b = createBill(household, FeeTypeCode.MANAGEMENT, "200000.00");
            Bill c = createBill(household, FeeTypeCode.PARKING_MOTORBIKE, "70000.00");
            billInInvoiceId = a.getId();
            billInInvoiceRf = assignBillRf(a);
            standaloneBillId = c.getId();
            standaloneBillRf = assignBillRf(c);

            var invoice = invoiceService.createInvoice(
                    new InvoiceCreateRequest(householdId, List.of(a.getId(), b.getId())), adminUserId);
            invoiceId = invoice.id();
            invoiceRf = invoice.paymentReferenceCode();

            campaignId = createCampaign().getId();
        });
    }

    /** Context of a resident in a different household, for anti-IDOR checks. */
    protected PortalContext otherHouseholdContext() {
        return new TransactionTemplate(transactionManager).execute(s -> {
            Household other = createHousehold();
            extraHouseholdIds.add(other.getId());
            Resident r = createResident(other);
            return new PortalContext(adminUserId, r.getId(), other.getId(), other.getApartment().getId());
        });
    }

    protected PortalContext ownContext() {
        return new PortalContext(adminUserId, residentId, householdId, apartmentId);
    }

    protected static vn.bluemoon.sepay.dto.SePayWebhookRequest webhook(
            long idOffset, String transferType, String account, String amount, String content) {
        return new vn.bluemoon.sepay.dto.SePayWebhookRequest(
                TX_ID_BASE + idOffset, "TESTBANK", "2026-12-01 10:00:00", account, null,
                null, content, transferType, null, new BigDecimal(amount), "REF" + idOffset, null);
    }

    protected static vn.bluemoon.sepay.dto.SePayWebhookRequest inbound(long idOffset, String amount, String content) {
        return webhook(idOffset, "in", RECEIVING_ACCOUNT, amount, content);
    }

    /** JWT of an ACTIVE USER linked to the given resident (deleted again in cleanup). */
    protected String portalToken(Long linkedResidentId) {
        String username = USER_PREFIX + linkedResidentId;
        jdbcTemplate.update("""
                INSERT INTO users (username, password_hash, full_name, email, phone, role, status, token_version,
                                   resident_id)
                VALUES (?, 'x', 'Portal SePay', ?, '0900000300', 'USER', 'ACTIVE', 0, ?)
                """, username, username + "@example.com", linkedResidentId);
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, username);
        return jwtService.generateToken(userId, UserRole.USER, 0);
    }

    @AfterEach
    void cleanupSePayFixture() {
        jdbcTemplate.update("DELETE FROM users WHERE username LIKE ?", USER_PREFIX + "%");
        List<Long> households = new ArrayList<>(extraHouseholdIds);
        households.add(householdId);
        String inHouseholds = households.stream().map(String::valueOf).reduce((x, y) -> x + "," + y).orElse("0");

        jdbcTemplate.update("DELETE FROM payments WHERE invoice_id IN (SELECT id FROM invoices WHERE household_id IN ("
                + inHouseholds + ")) OR bill_id IN (SELECT id FROM bills WHERE household_id IN (" + inHouseholds
                + ")) OR resident_contribution_id IN (SELECT id FROM resident_contributions WHERE contribution_id = ?)",
                campaignId);
        jdbcTemplate.update("DELETE FROM bank_transactions WHERE provider_transaction_id LIKE ?", TX_ID_BASE / 1000 + "%");
        jdbcTemplate.update("DELETE FROM payment_references WHERE invoice_id IN (SELECT id FROM invoices WHERE household_id IN ("
                + inHouseholds + ")) OR bill_id IN (SELECT id FROM bills WHERE household_id IN (" + inHouseholds
                + ")) OR resident_contribution_id IN (SELECT id FROM resident_contributions WHERE contribution_id = ?)",
                campaignId);
        jdbcTemplate.update("DELETE FROM invoice_items WHERE invoice_id IN (SELECT id FROM invoices WHERE household_id IN ("
                + inHouseholds + "))");
        jdbcTemplate.update("DELETE FROM invoices WHERE household_id IN (" + inHouseholds + ")");
        jdbcTemplate.update("DELETE FROM bills WHERE household_id IN (" + inHouseholds + ")");
        jdbcTemplate.update("DELETE FROM collection_periods WHERE id = ?", periodId);
        jdbcTemplate.update("DELETE FROM resident_contributions WHERE contribution_id = ?", campaignId);
        jdbcTemplate.update("DELETE FROM contributions WHERE id = ?", campaignId);
        jdbcTemplate.update("DELETE FROM contribution_types WHERE id = ?", contributionTypeId);
        jdbcTemplate.update("DELETE FROM residents WHERE household_id IN (" + inHouseholds + ")");
        jdbcTemplate.update("DELETE FROM households WHERE id IN (" + inHouseholds + ")");
        jdbcTemplate.update("DELETE FROM apartments WHERE code LIKE ?", PREFIX + "%");
        extraHouseholdIds.clear();
    }

    private Household createHousehold() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        Apartment apt = new Apartment();
        apt.setFloor(floorRepository.findByNumber(6).orElseThrow());
        apt.setCode(PREFIX + suffix);
        apt.setArea(new BigDecimal("65.00"));
        apt.setType(ApartmentType.STANDARD);
        apt.setStatus(ApartmentStatus.OCCUPIED);
        apt = apartmentRepository.save(apt);

        Household h = new Household();
        h.setApartment(apt);
        h.setCode(PREFIX + "H" + suffix);
        h.setStatus(HouseholdStatus.ACTIVE);
        h.setStartDate(LocalDate.of(2026, 1, 1));
        return householdRepository.save(h);
    }

    private Resident createResident(Household household) {
        Resident r = new Resident();
        r.setHousehold(household);
        r.setFullName(PREFIX + "Resident");
        r.setDateOfBirth(LocalDate.of(1990, 5, 20));
        r.setGender(Gender.MALE);
        r.setPhone("0901112233");
        r.setRelationshipToHead("Chu ho");
        r.setResidenceType(ResidenceType.PERMANENT);
        r.setStatus(ResidentStatus.ACTIVE);
        return residentRepository.save(r);
    }

    private CollectionPeriod createPeriod() {
        for (int attempt = 0; attempt < 100; attempt++) {
            short year = (short) ThreadLocalRandom.current().nextInt(2030, 2101);
            byte month = (byte) ThreadLocalRandom.current().nextInt(1, 13);
            if (!collectionPeriodRepository.existsByYearAndMonth(year, month)) {
                CollectionPeriod p = new CollectionPeriod();
                p.setYear(year);
                p.setMonth(month);
                p.setDueDate(LocalDate.of(year, month, 15));
                return collectionPeriodRepository.save(p);
            }
        }
        throw new IllegalStateException("No free collection period for test");
    }

    private Bill createBill(Household household, FeeTypeCode code, String amount) {
        Bill bill = new Bill();
        bill.setHousehold(household);
        bill.setApartment(household.getApartment());
        bill.setCollectionPeriod(collectionPeriodRepository.getReferenceById(periodId));
        bill.setFeeType(feeTypeRepository.findByCode(code).orElseThrow());
        bill.setAmount(new BigDecimal(amount));
        bill.setStatus(BillStatus.UNPAID);
        bill.setDueDate(LocalDate.now().plusDays(30));
        bill.setApartmentCode(household.getApartment().getCode());
        return billRepository.save(bill);
    }

    private String assignBillRf(Bill bill) {
        String rf = paymentReferenceService.generateForBill(bill);
        bill.setPaymentReferenceCode(rf);
        return rf;
    }

    private Contribution createCampaign() {
        ContributionType type = new ContributionType();
        type.setName(PREFIX + UUID.randomUUID());
        type = contributionTypeRepository.save(type);
        contributionTypeId = type.getId();

        Contribution c = new Contribution();
        c.setContributionType(type);
        c.setTitle(PREFIX + "Campaign");
        c.setStartDate(LocalDate.now().minusDays(1));
        c.setEndDate(LocalDate.now().plusDays(30));
        c.setStatus(ContributionStatus.ACTIVE);
        return contributionRepository.save(c);
    }
}
