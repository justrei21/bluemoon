package vn.bluemoon.apartment.dto;

import vn.bluemoon.apartment.entity.FloorType;

public record FloorResponse(
        Long id,
        Integer number,
        FloorType type) {}
