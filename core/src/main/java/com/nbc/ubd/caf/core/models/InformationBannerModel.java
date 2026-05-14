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

import com.day.cq.wcm.api.WCMMode;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.Required;
import org.apache.sling.models.annotations.injectorspecific.Self;

import javax.annotation.PostConstruct;
import javax.inject.Inject;
import javax.jcr.RepositoryException;

@Model(adaptables = {Resource.class, SlingHttpServletRequest.class},
		defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL)
public class InformationBannerModel {

	@Self
	@Required
	private SlingHttpServletRequest request;

	@Inject
	@Required
	private transient RunModesConfig runModesConfig;

	@Inject
	@Getter
	String message;

	@Getter
	boolean editMode = false;

	@Getter
	boolean showPlaceholder = false;

	@PostConstruct
	protected void init() throws RepositoryException {

		if (runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)
				&& (WCMMode.EDIT.equals(WCMMode.fromRequest(request)) || WCMMode.DESIGN.equals(WCMMode.fromRequest(request)))) {
			editMode = true;
			showPlaceholder = StringUtils.isEmpty(message);
		}
	}

}
