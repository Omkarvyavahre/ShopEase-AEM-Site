package com.nbc.ubd.caf.core.pojos.RSG;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class RSGCompany {

    private rsgCompanyType companyType;
    private String companyCode = "";
    private String companyName = "";
    private String companyCUGName = "";
    private String address1 = "";
    private String address2 = "";
    private String address3 = "";
    private String address4 = "";
    private String address5 = "";
    private String city = "";
    private String stateCode = "";
    private String country = "";
    private String phone = "";
    private String fax = "";
    private String website = "";
    private String zip = "";
    private String dealMakerCode = "";
    private List<RSGContract> contracts = new ArrayList<>();

    private List<RSGUser> users = new ArrayList<>();

    public enum rsgCompanyType {
        Agent, Licensee
    }
}
