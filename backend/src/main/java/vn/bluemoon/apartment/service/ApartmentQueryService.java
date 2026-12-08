package vn.bluemoon.apartment.service;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.dto.ApartmentSummary;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.repository.ApartmentRepository;

/**
 * Read-only query service for apartment data shared across modules.
 */
@Service
@Transactional(readOnly = true)
public class ApartmentQueryService {

    private final ApartmentRepository apartmentRepository;

    public ApartmentQueryService(ApartmentRepository apartmentRepository) {
        this.apartmentRepository = apartmentRepository;
    }

    public Optional<ApartmentSummary> findById(Long apartmentId) {
        if (apartmentId == null) {
            return Optional.empty();
        }
        return apartmentRepository.findByIdAndDeletedFalse(apartmentId)
                .map(ApartmentQueryService::toSummary);
    }

    public Optional<ApartmentSummary> findByCode(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        return apartmentRepository.findByCodeAndDeletedFalse(code.trim())
                .map(ApartmentQueryService::toSummary);
    }

    public List<ApartmentSummary> findAllActive() {
        return apartmentRepository.findAllByDeletedFalseOrderByCodeAsc()
                .stream()
                .map(ApartmentQueryService::toSummary)
                .toList();
    }

    public List<ApartmentSummary> findAllBillable() {
        return apartmentRepository
                .findAllByDeletedFalseAndStatusNotOrderByCodeAsc(ApartmentStatus.NOT_HANDED_OVER)
                .stream()
                .map(ApartmentQueryService::toSummary)
                .toList();
    }

    private static ApartmentSummary toSummary(Apartment apartment) {
        return new ApartmentSummary(
                apartment.getId(),
                apartment.getCode(),
                apartment.getArea(),
                apartment.getType(),
                apartment.getStatus());
    }
}
