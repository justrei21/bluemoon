package vn.bluemoon.passwordreset.service;

import vn.bluemoon.common.exception.BusinessRuleException;

/**
 * Single generic failure for every reset problem (unknown user, wrong/expired/used/locked OTP) so the response never
 * reveals which check failed or whether the account exists.
 */
public class InvalidOtpException extends BusinessRuleException {

    public InvalidOtpException() {
        super("Invalid or expired OTP");
    }
}
