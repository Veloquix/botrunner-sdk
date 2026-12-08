package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonTypeInfo;

/** The shape of the data an outcome returns. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
public abstract sealed class OutcomeData permits TextOutcomeData, ValuesOutcomeData, JsonOutcomeData {
    /** Creates the outcome data. */
    OutcomeData() {
    }
}
