package vn.bluemoon.sepay.controller;

import jakarta.validation.Valid;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.sepay.dto.SePayWebhookRequest;
import vn.bluemoon.sepay.service.SePayWebhookService;

@RestController
@RequestMapping("/api/webhooks")
public class SePayWebhookController {

    private static final Logger log = LoggerFactory.getLogger(SePayWebhookController.class);

    private final SePayWebhookService sePayWebhookService;

    public SePayWebhookController(SePayWebhookService sePayWebhookService) {
        this.sePayWebhookService = sePayWebhookService;
    }

    @PostMapping("/sepay")
    public ResponseEntity<Map<String, Object>> receiveWebhook(@RequestBody @Valid SePayWebhookRequest request) {
        try {
            sePayWebhookService.processWebhook(request);
        } catch (DataIntegrityViolationException e) {
            // A concurrent delivery of the same id won the UNIQUE race; anything else must fail so SePay retries.
            if (!sePayWebhookService.isRecorded(request.id())) {
                throw e;
            }
            log.debug("Concurrent duplicate SePay webhook ignored: id={}", request.id());
        }
        return ResponseEntity.ok(Map.of("success", true));
    }
}
