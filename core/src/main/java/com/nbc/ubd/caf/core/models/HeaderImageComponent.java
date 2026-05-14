package com.nbc.ubd.caf.core.models;

import com.adobe.cq.wcm.core.components.models.Image;
import lombok.Getter;
import lombok.experimental.Delegate;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.Via;
import org.apache.sling.models.annotations.injectorspecific.ChildResource;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.apache.sling.models.annotations.injectorspecific.SlingObject;
import org.apache.sling.models.annotations.via.ResourceSuperType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Model(
        adaptables = {Resource.class, SlingHttpServletRequest.class},
        adapters = Image.class, // Adapts to the CC model interface
        resourceType = HeaderImageComponent.RESOURCE_TYPE, // Maps to CAF component, not the CC component
        defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL // No properties? No problem!
)
public class HeaderImageComponent implements Image {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());
    protected static final String RESOURCE_TYPE = "caf/components/image-header";

    @Self // Indicates that we are resolving the current resource
    @Via(type = ResourceSuperType.class) // Resolve not as this model, but as the model of our supertype (ie: CC Image)
    @Delegate(excludes = DelegationExclusion.class)
    // Delegate all our methods to the CC Image except those defined below
    private Image original;

    @SlingObject
    protected SlingHttpServletRequest request;

    @Getter
    @ChildResource(name = "overlaySearchBar")
    String overlaySearchBar;


    private interface DelegationExclusion { // Here we define the methods we want to override
        String getDocumentPath(); // Override the method which determines the asset path
    }
}