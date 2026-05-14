package com.nbc.ubd.caf.core.services;

public interface CAFEventAuditingService {

	boolean addDownloadEntry(String userId, String assetPath);

	boolean addCAFTermsAgreementEntry(String userId, String pagePath);
}
