package com.ridecircle.model;

import java.util.Objects;

public class Area {

    private Integer areaId;
    private String areaName;

    public Area() {
    }

    public Area(Integer areaId, String areaName) {
        this.areaId = areaId;
        this.areaName = areaName;
    }

    public Integer getAreaId() {
        return areaId;
    }

    public void setAreaId(Integer areaId) {
        this.areaId = areaId;
    }

    public String getAreaName() {
        return areaName;
    }

    public void setAreaName(String areaName) {
        this.areaName = areaName;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Area area)) return false;
        return Objects.equals(areaId, area.areaId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(areaId);
    }
}
