package com.nbc.ubd.caf.core.pojos;

import lombok.Getter;
import lombok.Setter;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;

import java.util.Collection;

@Getter
@Setter
@Model(adaptables = { Resource.class }, defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL)
public class ValidatedCollection {

	private long TotalBytes;
	private Collection<String> ValidAssetPaths;
	private Collection<String> InvalidAssetPaths;

}