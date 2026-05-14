package com.nbc.ubd.caf.core.models;

import com.adobe.cq.wcm.core.components.models.Page;
import com.day.cq.wcm.api.components.ComponentContext;
import com.nbc.ubd.caf.core.services.UserPreferencesService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import lombok.experimental.Delegate;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.Required;
import org.apache.sling.models.annotations.Via;
import org.apache.sling.models.annotations.injectorspecific.ScriptVariable;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.apache.sling.models.annotations.injectorspecific.SlingObject;
import org.apache.sling.models.annotations.injectorspecific.ValueMapValue;
import org.apache.sling.models.annotations.via.ResourceSuperType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.inject.Inject;
import java.util.Set;

@Model(
        adaptables = {Resource.class, SlingHttpServletRequest.class},
        adapters = Page.class, // Adapts to the CC model interface, that is inherited by the ASC component that this CAF component inherits
        resourceType = CustomPageComponentModel.RESOURCE_TYPE, // Maps to CAF component, not the CC or ASC component
        defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL // No properties? No problem!
)
public class CustomPageComponentModel implements Page {

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());
    protected static final String RESOURCE_TYPE = "caf/components/asset-share-commons/structure/page";

    @Self // Indicates that we are resolving the current resource
    @Via(type = ResourceSuperType.class) // Resolve not as this model, but as the model of our supertype (ie: CC Image)
    @Delegate(excludes = DelegationExclusion.class)
    // Delegate all our methods to the CC Page component except those defined below
    private Page original;

    @SlingObject
    protected ResourceResolver resourceResolver;

    @SlingObject
    protected SlingHttpServletRequest request;

    @SlingObject
    protected SlingHttpServletResponse response;

    @ValueMapValue
    private String cssClassNames; // use this format, from the overridden method name, to get current value in this variable automatically

    @ScriptVariable
    private ComponentContext componentContext;

    @Inject
    @Required
    private transient UserPreferencesService userPreferencesService;

    final String THEME_CLASS_SUFFIX = "-theme-mode";

    @Override
    public String getCssClassNames() {

        // get theme mode
        String theme_mode = CAFUtils.getThemeMode(userPreferencesService, resourceResolver, request, response);

        // add theme mode to body tag classes
        if (StringUtils.isEmpty(cssClassNames)) {

            // get from scratch instead of from getCssClassNames because getCssClassNames is coming back null
            cssClassNames = "";
            Set<String> cssClassesSet = componentContext.getCssClassNames();
            if (null != cssClassesSet && cssClassesSet.size() > 0) {
                cssClassNames = StringUtils.join(cssClassesSet, " ");
                cssClassNames += " ";
            }
        }

        // apply theme mode class
        cssClassNames += theme_mode + THEME_CLASS_SUFFIX;

        return cssClassNames;
    }

    private interface DelegationExclusion { // Here we define the methods we want to override
        String getCssClassNames(); // Override the method which determines the body tag class names
    }
}