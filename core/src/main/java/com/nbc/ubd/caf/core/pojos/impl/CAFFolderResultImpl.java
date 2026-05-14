package com.nbc.ubd.caf.core.pojos.impl;

import com.nbc.ubd.caf.core.pojos.CAFFolderResult;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;

import javax.annotation.PostConstruct;

@Model(
		adaptables = {SlingHttpServletRequest.class},
		adapters = {CAFFolderResult.class},
		defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL
)
public class CAFFolderResultImpl extends CAFFolderModelImpl implements CAFFolderResult {
	public CAFFolderResultImpl() {
	}

	@PostConstruct
	public void init() {
		super.init();
	}

	public String getType() {
		return "asset";
	}
}
