package com.nbc.ubd.caf.core.pojos.RSG;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
public class RSGContract {
    private String contractIndivNo;
    private String contractParentNo;
    private String companyCode;
    private String companyName;
    private RSGDealMaker dealMaker;
    private String currentStatus;
    private LocalDate termStartDt;
    private LocalDate termEndDt;
    private LocalDate loadDate;
    private boolean inTerm;
    private String territory;
    private String category;
    private List<RSGProperty> properties;
    private List<RSGTerritory> territories;
    private List<RSGCategory> categories;
    private List<RSGChannel> salesChannels;
}
