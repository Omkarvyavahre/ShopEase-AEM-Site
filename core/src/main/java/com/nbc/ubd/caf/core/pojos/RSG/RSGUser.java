package com.nbc.ubd.caf.core.pojos.RSG;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RSGUser {

    private rsgUserType userType;
    private String companyCode = "";
    private String statusName = "";
    private String contactID = "";
    private String firstName = "";
    private String middleName = "";
    private String lastName = "";
    private String jobTitle = "";
    private String displayName = "";
    private String phoneBusiness = "";
    private String phoneCell = "";
    private String fax = "";
    private String emailAddress1 = "";
    private String emailAddress2 = "";
    private String address1 = "";
    private String address2 = "";
    private String city = "";
    private String state = "";
    private String country = "";
    private String zipCode = "";

    public enum rsgUserType {
        Agent, Licensee
    }

}
