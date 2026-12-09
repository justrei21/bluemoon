package vn.bluemoon.payment.service;

import java.security.SecureRandom;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.Invoice;
import vn.bluemoon.contribution.entity.ResidentContribution;
import vn.bluemoon.payment.entity.PaymentReference;
import vn.bluemoon.payment.repository.PaymentReferenceRepository;

@Service
public class PaymentReferenceService {

    private static final String PREFIX = "RF";
    private static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final int RANDOM_PART_LENGTH = 20;
    private static final int MAX_RETRIES = 10;

    private final PaymentReferenceRepository paymentReferenceRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    public PaymentReferenceService(PaymentReferenceRepository paymentReferenceRepository) {
        this.paymentReferenceRepository = paymentReferenceRepository;
    }

    /**
     * Generates a unique RF... code, persists a PaymentReference linked to the invoice,
     * and returns the generated code. Must be called inside the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public String generateForInvoice(Invoice invoice) {
        String code = generateUniqueCode();
        PaymentReference ref = new PaymentReference();
        ref.setCode(code);
        ref.setInvoice(invoice);
        paymentReferenceRepository.save(ref);
        return code;
    }

    /**
     * Generates a unique RF... code, persists a PaymentReference linked to the bill,
     * and returns the generated code. Must be called inside the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public String generateForBill(Bill bill) {
        String code = generateUniqueCode();
        PaymentReference ref = new PaymentReference();
        ref.setCode(code);
        ref.setBill(bill);
        paymentReferenceRepository.save(ref);
        return code;
    }

    /**
     * Generates a unique RF... code, persists a PaymentReference linked to the resident contribution,
     * and returns the generated code. Must be called inside the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public String generateForContribution(ResidentContribution residentContribution) {
        String code = generateUniqueCode();
        PaymentReference ref = new PaymentReference();
        ref.setCode(code);
        ref.setResidentContribution(residentContribution);
        paymentReferenceRepository.save(ref);
        return code;
    }

    private String generateUniqueCode() {
        for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {
            String code = PREFIX + randomAlphanumeric(RANDOM_PART_LENGTH);
            if (!paymentReferenceRepository.existsByCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Failed to generate unique payment reference code after " + MAX_RETRIES + " attempts");
    }

    private String randomAlphanumeric(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(ALPHABET.charAt(secureRandom.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
