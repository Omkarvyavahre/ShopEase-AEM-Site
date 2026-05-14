package com.nbc.ubd.caf.core.models;

import com.day.cq.dam.api.DamConstants;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import lombok.Getter;
import org.apache.sling.api.SlingException;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.PostConstruct;
import javax.jcr.RepositoryException;

@Model(
		adaptables = {SlingHttpServletRequest.class}
		, defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL)
public class AudioComponentModel {

	@Self
	SlingHttpServletRequest request;

	@Getter
	String path;

	@Getter
	String mimeType;

	private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

	@PostConstruct
	protected void init() throws RepositoryException {

		try {
			Resource resource = request.getRequestPathInfo().getSuffixResource();

			if (null != resource) {
				path = resource.getPath() + CAFConstants.RENDITION_SUFFIX;
				Resource metadataResource = resource.getChild(CAFConstants.JCR_CONTENT_METADATA);

				if (null != metadataResource) {
					ValueMap valueMap = metadataResource.getValueMap();
					if (valueMap.containsKey(DamConstants.DC_FORMAT)) {
						mimeType = valueMap.get(DamConstants.DC_FORMAT, String.class);
					}
				}
			}
		}
		catch (ClassCastException | SlingException ex) {
			logger.error("error loading resource in audio component with path " + request.getRequestPathInfo());
		}
	}
}
