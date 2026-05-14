package com.nbc.ubd.caf.core.services.impl;

import com.adobe.aem.commons.assetshare.search.results.Result;
import com.adobe.aem.commons.assetshare.search.results.Results;
import lombok.Getter;
import lombok.Setter;
import org.apache.sling.api.resource.ResourceResolverFactory;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.api.wrappers.ValueMapDecorator;
import org.osgi.service.component.annotations.Reference;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public abstract class CustomAbstractResultsImpl implements Results {
    protected List<Result> results;

    @Getter @Setter
    protected HashMap<String, Boolean> canDownloadMap = new HashMap<>();

    @Getter @Setter
    protected HashMap<String, Boolean> watermarkRequiredMap = new HashMap<>();

    @Getter @Setter
    protected HashMap<String, String> htmlMap = new HashMap<>();

    @Getter @Setter
    protected HashMap<String, String[]> restrictionsMap = new HashMap<>();

    @Getter @Setter
    protected HashMap<String, String> restrictionsConcatMap = new HashMap<>();

    @Getter @Setter
    protected boolean inThisCollection;

    protected String userId;

    protected boolean moreThanTotal = false;

    protected boolean more = false;

    protected long total = 0L;

    protected long size = 0L;

    protected Long nextOffset;

    protected Results.Status status;

    protected long timeTaken = -1L;

    protected long runningTotal;

    protected ValueMap additionalData = (ValueMap) new ValueMapDecorator(new HashMap<>());

    protected Map<String, Long> facetsMap = new HashMap<>();

    @Getter
    protected List<Result> featuredResults = Collections.emptyList();

    @Reference
    private transient ResourceResolverFactory resolverFactory;

    @Getter
    protected String resultsHeader;

    @Getter
    protected String resultsBannerSrcUrl;

    public List<Result> getResults() {
        return this.results;
    }

    public long getRunningTotal() {
        return this.runningTotal;
    }

    public long getSize() {
        return this.size;
    }

    public long getTotal() {
        return this.total;
    }

    public boolean isMoreThanTotal() {
        return this.moreThanTotal;
    }

    public boolean isMore() {
        return this.more;
    }

    public long getTimeTaken() {
        return this.timeTaken;
    }

    public long getNextOffset() {
        return this.nextOffset.longValue();
    }

    public Results.Status getStatus() {
        return this.status;
    }

    public ValueMap getAdditionalData() {
        return this.additionalData;
    }

}
