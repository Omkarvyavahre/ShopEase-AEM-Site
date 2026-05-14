package com.nbc.ubd.caf.core.services;

import com.nbc.ubd.caf.core.pojos.AzureUserPreferences.AzureUserPreferenceModel;
import com.nbc.ubd.caf.core.pojos.AzureUserPreferences.AzureUserPreferencesModel;
import org.apache.sling.api.SlingHttpServletResponse;

import javax.jcr.Session;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Collection;

public interface UserPreferencesService {

	AzureUserPreferencesModel getUserPreferences(String email, Session session, HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse);

	AzureUserPreferencesModel upsertUserPreferences(AzureUserPreferencesModel preferences, SlingHttpServletResponse response);

	String GetUserPreferenceValue(String preferenceName, Collection<AzureUserPreferenceModel> preferences);

}
