package com.nbc.ubd.caf.core.pojos.SearchResultsMetadataRequest;

import lombok.Getter;
import lombok.Setter;

import java.util.Collection;

@Getter
@Setter
public class SearchResultsExtendedMetadataItem {

	private String path;

	private Collection<String> restrictions;

	private boolean watermark_required;
}
