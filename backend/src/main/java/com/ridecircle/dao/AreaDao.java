package com.ridecircle.dao;

import com.ridecircle.model.Area;

import java.util.List;
import java.util.Optional;

public interface AreaDao {

    List<Area> findAll();

    Optional<Area> findById(Integer areaId);

    Optional<Area> findByName(String areaName);
}
