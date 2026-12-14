package vn.bluemoon.config;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.stereotype.Component;

@Component
public class StartupSecretCheck implements BeanPostProcessor {

    private final SecretValidator secretValidator;

    public StartupSecretCheck(SecretValidator secretValidator) {
        this.secretValidator = secretValidator;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        if (bean instanceof AppProperties appProperties) {
            secretValidator.validateJwtSecret(
                    appProperties.getJwt() == null ? null : appProperties.getJwt().getSecret());
            secretValidator.validateCorsAllowedOrigins(
                    appProperties.getCors() == null ? null : appProperties.getCors().getAllowedOrigins());
            secretValidator.validateSepay(appProperties.getSepay());
            secretValidator.validateMail(appProperties.getMail());
        } else if (bean instanceof DataSourceProperties dataSourceProperties) {
            secretValidator.validateDatasourceSecrets(
                    dataSourceProperties.getUrl(),
                    dataSourceProperties.getUsername(),
                    dataSourceProperties.getPassword());
        }
        return bean;
    }
}
