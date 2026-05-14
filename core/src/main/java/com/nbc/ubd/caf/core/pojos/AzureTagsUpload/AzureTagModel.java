package com.nbc.ubd.caf.core.pojos.AzureTagsUpload;

import lombok.Getter;
import lombok.Setter;

import java.util.Collection;

@Getter
@Setter
public class AzureTagModel {

	private String tagId;
	private String displayName;
	private Collection<String> taxonomyPath;
	private String property;
	private double suggestedBoost;
	private Collection<String> synonyms;
	private Collection<String> examples;
	private Collection<String> useCases;

}
