package com.nbc.ubd.caf.core.services;

import com.nbc.ubd.caf.core.pojos.AzureDeleteTOTPResponse;
import com.nbc.ubd.caf.core.pojos.AzureNewUserResponse;
import com.nbc.ubd.caf.core.utilities.TenantUtils;

public interface AzureRegistrationService {

	AzureNewUserResponse createUser(String email, String firstname, String lastname, TenantUtils.Tenant tenant);

	AzureDeleteTOTPResponse resetOTP(String email, TenantUtils.Tenant tenant);
}
