package com.nbc.ubd.caf.core.pojos.AzureUserPreferences;

import com.nbc.ubd.caf.core.pojos.AzureUserModel;
import lombok.Getter;
import lombok.Setter;

import java.util.Collection;

@Getter
@Setter
public class AzureUserPreferencesModel {

	private AzureUserModel user;
	private String host;
	private Collection<AzureUserPreferenceModel> userPreferences;
	private String errorMessage;

}
