package com.bigdata.training.dto;

import lombok.Data;

import java.util.Map;

@Data
public class SettingsUpdateRequest {

    private Map<String, String> values;
}
