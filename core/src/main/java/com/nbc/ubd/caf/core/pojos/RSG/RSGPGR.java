package com.nbc.ubd.caf.core.pojos.RSG;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class RSGPGR {

    private String contractIndivNo = "";
    private String contractParentNo = "";
    private String propertyIds = "";
    private String categoryIds = "";
    private String territoryIds = "";
    private String distributionChannels = "";
    private String numberOfSamples = "";
    private String assetReleaseFlag = "";
    private LocalDate startDate = null;
    private LocalDate endDate = null;
    private boolean inTerm = false;

}
