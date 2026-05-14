package com.nbc.ubd.caf.core.models;

import com.nbc.ubd.caf.core.config.AzureFunctionsConfig;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.injectorspecific.OSGiService;

@Model(
        adaptables = {org.apache.sling.api.resource.Resource.class},
        defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL
)
public class CustomConfigSettingsModel {

    @OSGiService
    private AzureFunctionsConfig azureFunctionsConfig;

    // ***** DO NOT EXPOSE ANY SENSITIVE CONFIG SETTINGS TO HTL ***** //

    public boolean isNlpEnabled() {

        return azureFunctionsConfig.isAzure_nlp_enabled();
    }

    // ***** DO NOT EXPOSE ANY SENSITIVE CONFIG SETTINGS TO HTL ***** //
}