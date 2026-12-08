package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** An outcome's data as named values. */
@JsonTypeName("KVPsOutcomeData")
public final class ValuesOutcomeData extends OutcomeData {
    @JsonProperty("kvPs")
    private List<Field> values;

    /** Creates the values outcome data from its values. */
    public ValuesOutcomeData(Field... values) {
        this.values = new ArrayList<>(Arrays.asList(values));
    }

    /** Returns the values the model fills in; the list can be changed in place. */
    public List<Field> values() {
        return values;
    }
}
