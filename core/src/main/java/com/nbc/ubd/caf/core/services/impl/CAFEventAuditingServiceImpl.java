package com.nbc.ubd.caf.core.services.impl;

import com.day.cq.audit.AuditLog;
import com.day.cq.audit.AuditLogEntry;
import com.day.cq.dam.api.DamEvent;
import com.day.cq.wcm.api.PageEvent;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.services.CAFEventAuditingService;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Date;

@Component(service = CAFEventAuditingService.class, immediate = true, property = {
		Constants.SERVICE_DESCRIPTION + "=CAF Event Auditing Service" })
public class CAFEventAuditingServiceImpl implements CAFEventAuditingService {

	@Reference
	private transient AuditLog auditLog;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@Override
	public boolean addDownloadEntry(String userId, String assetPath) {

		AuditLogEntry entry = new AuditLogEntry(DamEvent.EVENT_TOPIC, new Date(), userId, assetPath, CAFConstants.ASSET_DOWNLOADED, null);
		auditLog.add(entry);

		return true;
	}

	@Override
	public boolean addCAFTermsAgreementEntry(String userId, String pagePath) {

		AuditLogEntry entry = new AuditLogEntry(PageEvent.EVENT_TOPIC, new Date(), userId, pagePath, CAFConstants.CAF_TERMS_ACCEPTED, null);
		auditLog.add(entry);

		return true;
	}
}
