package com.nbc.ubd.caf.core.pojos;

import com.adobe.aem.commons.assetshare.search.results.Result;
import org.osgi.annotation.versioning.ConsumerType;

@ConsumerType
public interface CAFFolderResult extends CAFFolderModel, Result {
	String TYPE = "asset";

	String getPath();

	String getName();
}
