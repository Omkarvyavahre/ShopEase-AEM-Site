package com.nbc.ubd.caf.core.pojos;

import lombok.Getter;
import lombok.Setter;

import java.util.Collection;

@Getter
@Setter
public class AzureNewUserResponse {

    private String errorCode;
    private String id;
    private String message;
    private String password;
    private String status;
	private Collection<String> errorMessages;

}
