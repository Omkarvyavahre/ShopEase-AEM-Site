package com.nbc.ubd.caf.core.pojos;

import lombok.Getter;
import lombok.Setter;

import java.util.Collection;

@Getter
@Setter
public class AzureDeleteTOTPResponse {

	private String errorCode;
	private String message;
	private String status;
	private Collection<String> errorMessages;

}
