package com.nbc.ubd.caf.core.pojos.SearchResultsMetadataRequest;

import lombok.Getter;
import lombok.Setter;

import java.util.Collection;

@Getter
@Setter
public class SearchResultsMetadataRequestModel {

	private Collection<SearchResultsExtendedMetadataItem> results;

}
