package com.nbc.ubd.caf.core.pojos.RSG;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class RSGPropertyGroupAccessRemovalObject {

    private String propertyGroupDescriptiveName = "";
    private List<String> companyGroupJcrIdsToRemove = new ArrayList<>();

}
