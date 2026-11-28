package com.ridecircle.model.enums;

public enum VehicleType {
    SEDAN("Sedan"),
    SCOOTER("Scooter"),
    MICROBUS("Microbus"),
    CNG("CNG"),
    RICKSHAW("Rickshaw");

    private final String label;

    VehicleType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
