package com.nbc.ubd.caf.core.pojos;

import lombok.Getter;
import lombok.Setter;

import java.util.Collection;

@Setter
@Getter
public class AzureBearerToken {

	private String bearerToken;
	private Collection<String> errorMessages;

}
