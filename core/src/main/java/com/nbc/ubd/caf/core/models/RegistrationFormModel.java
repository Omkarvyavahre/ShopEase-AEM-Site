/*
 *  Copyright 2015 Adobe Systems Incorporated
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package com.nbc.ubd.caf.core.models;

import com.nbc.ubd.caf.core.config.DomainConfig;
import com.nbc.ubd.caf.core.utilities.TenantUtils;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.Required;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.PostConstruct;
import javax.inject.Inject;
import javax.jcr.RepositoryException;
import java.util.List;

@Model(adaptables = {Resource.class, SlingHttpServletRequest.class},
		defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL)
public class RegistrationFormModel {

	@Self
	@Required
	private SlingHttpServletRequest request;

	@Inject
	@Required
	private transient List<DomainConfig> domainConfigs;

	@Getter
	boolean recaptchaEnable;

	@Getter
	String htmlKey;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@PostConstruct
    public void init() throws RepositoryException {

		DomainConfig domainConfig = TenantUtils.GetTenantDomainConfigFromURI(request.getRequestURI(), request.getRequestURI() + (StringUtils.isNotEmpty(request.getQueryString()) ? "?" + request.getQueryString() : ""), domainConfigs, request);
		if (null != domainConfig) {
			recaptchaEnable = domainConfig.isRecaptcha_enable();
			htmlKey = domainConfig.getRecaptcha_html_key();
		}
	}
}
