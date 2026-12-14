package vn.bluemoon.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SecretValidatorSepayTest {

    private final SecretValidator validator = new SecretValidator();

    @Test
    void disabledSepayNeverBlocksStartup() {
        AppProperties.Sepay sepay = new AppProperties.Sepay();

        assertThatCode(() -> validator.validateSepay(sepay)).doesNotThrowAnyException();
        assertThatCode(() -> validator.validateSepay(null)).doesNotThrowAnyException();
    }

    @Test
    void enabledSepayRequiresKeyBankCodeAndAccountNumber() {
        AppProperties.Sepay sepay = complete();
        sepay.setWebhookApiKey(" ");
        assertThatThrownBy(() -> validator.validateSepay(sepay)).hasMessageContaining("SEPAY_WEBHOOK_API_KEY");

        AppProperties.Sepay noBank = complete();
        noBank.setBankCode(null);
        assertThatThrownBy(() -> validator.validateSepay(noBank)).hasMessageContaining("SEPAY_BANK_CODE");

        AppProperties.Sepay noAccount = complete();
        noAccount.setAccountNumber("");
        assertThatThrownBy(() -> validator.validateSepay(noAccount)).hasMessageContaining("SEPAY_ACCOUNT_NUMBER");

        AppProperties.Sepay placeholder = complete();
        placeholder.setWebhookApiKey("${SEPAY_WEBHOOK_API_KEY}");
        assertThatThrownBy(() -> validator.validateSepay(placeholder)).hasMessageContaining("Unresolved placeholder");
    }

    @Test
    void enabledSepayAcceptsCompleteConfigurationWithoutAccountName() {
        AppProperties.Sepay sepay = complete();
        sepay.setAccountName(null);

        assertThatCode(() -> validator.validateSepay(sepay)).doesNotThrowAnyException();
    }

    private static AppProperties.Sepay complete() {
        AppProperties.Sepay sepay = new AppProperties.Sepay();
        sepay.setEnabled(true);
        sepay.setWebhookApiKey("some-configured-key");
        sepay.setBankCode("MBBank");
        sepay.setAccountNumber("0123456789");
        sepay.setAccountName("BLUEMOON");
        return sepay;
    }
}
