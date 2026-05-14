package com.nbc.ubd.caf.core.models;

import com.day.cq.wcm.api.Page;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.models.annotations.DefaultInjectionStrategy;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.Required;
import org.apache.sling.models.annotations.injectorspecific.Self;

import javax.annotation.PostConstruct;
import javax.inject.Inject;

@Model(adaptables = {Resource.class, SlingHttpServletRequest.class},
        defaultInjectionStrategy = DefaultInjectionStrategy.OPTIONAL)
public class PageTitleModel {

    @Self
    @Required
    private SlingHttpServletRequest request;

    @Inject
    @Required
    private Page currentPage;

    @Getter
    private String pageTitle;

    @PostConstruct
    protected void init() {

        String collectionName = CAFUtils.AzureUserCollections.GetCollectionNameFromQueryString(request);

        if (StringUtils.isNotBlank(collectionName)) {
            pageTitle = collectionName;
        }
        else {
            pageTitle = currentPage.getTitle();
        }
    }
}
