package vn.bluemoon.billing.controller;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.billing.dto.BillResponse;
import vn.bluemoon.billing.service.InvoiceService;
import vn.bluemoon.common.dto.ApiResponse;

@RestController
@RequestMapping("/api/bills")
@PreAuthorize("hasRole('ADMIN')")
public class BillController {

    private final InvoiceService invoiceService;

    public BillController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    /** Lists UNPAID bills for a household (used by the invoice-creation screen). */
    @GetMapping
    public ResponseEntity<ApiResponse<List<BillResponse>>> listUnpaidByHousehold(
            @RequestParam Long householdId) {
        return ResponseEntity.ok(ApiResponse.ok(invoiceService.listUnpaidBillsByHousehold(householdId)));
    }
}
