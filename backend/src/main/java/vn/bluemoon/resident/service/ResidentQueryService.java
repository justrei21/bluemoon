package vn.bluemoon.resident.service;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.repository.ResidentRepository;

/**
 * Cross-module query/lock service exposing non-deleted {@link Resident} lookups
 * without leaking {@link ResidentRepository} outside the resident module.
 */
@Service
public class ResidentQueryService {

    private final ResidentRepository residentRepository;

    public ResidentQueryService(ResidentRepository residentRepository) {
        this.residentRepository = residentRepository;
    }

    @Transactional(readOnly = true)
    public Optional<Resident> findNonDeletedById(Long residentId) {
        if (residentId == null) {
            return Optional.empty();
        }
        return residentRepository.findByIdAndDeletedFalse(residentId);
    }

    @Transactional
    public Optional<Resident> findByIdForUpdate(Long residentId) {
        if (residentId == null) {
            return Optional.empty();
        }
        return residentRepository.findByIdForUpdate(residentId);
    }
}
