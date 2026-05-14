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

import com.nbc.ubd.caf.core.config.EncryptionConfig;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.Required;
import org.apache.sling.models.annotations.injectorspecific.SlingObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.PostConstruct;
import javax.inject.Inject;
import javax.jcr.RepositoryException;
import javax.jcr.Session;

@Model(adaptables = {Resource.class, SlingHttpServletRequest.class},
		defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL)
public class DataLayerModel {

	@SlingObject
	private ResourceResolver resourceResolver;

	@Inject
	@Required
	private EncryptionConfig encryptionConfig;

	@Getter
	String adleu;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@PostConstruct
    public void init() throws RepositoryException {

		String uid = CAFUtils.getAdministrativeUserIdAsEmailOrIdFromProfile(resourceResolver.adaptTo(Session.class));
		if (StringUtils.isNotEmpty(uid)) {
			adleu = CAFUtils.EncryptionUtil.hashWithSHA256(uid, encryptionConfig);
		}
	}
}
