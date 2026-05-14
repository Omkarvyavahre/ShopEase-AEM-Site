package com.nbc.ubd.caf.core.ascextensions.impl;

//import com.adobe.aem.commons.assetshare.content.renditions.download.async.DownloadEntry;
import com.adobe.cq.dam.download.api.DownloadArtifact;
import com.adobe.cq.dam.download.api.DownloadProgress;
import com.day.cq.dam.commons.util.UIHelper;
import com.nbc.ubd.caf.core.ascextensions.CustomDownloadEntry;
import org.apache.sling.api.SlingHttpServletRequest;

import java.util.Calendar;
import java.util.Collection;
import java.util.Collections;

public class CustomDownloadEntryImpl implements CustomDownloadEntry {

    private final String id;
    private final DownloadProgress downloadProgress;
    private final DownloadArtifact downloadArtifact;
    private final SlingHttpServletRequest request;

    public CustomDownloadEntryImpl(final SlingHttpServletRequest request, final String id, final DownloadProgress downloadProgress) {
        this.request = request;
        this.id = id;
        this.downloadProgress = downloadProgress;

        if (downloadProgress.getArtifacts().iterator().hasNext()) {
            this.downloadArtifact = downloadProgress.getArtifacts().iterator().next();
        } else {
            this.downloadArtifact = null;
        }
    }

    @Override
    public String getId() {
        return id;
    }

    @Override
    public Calendar getStarted() {
        return downloadProgress.getStarted();
    }

    @Override
    public Calendar getFinished() {
        return downloadProgress.getFinished();
    }

    @Override
    public DownloadProgress.Status getStatus() {
        return downloadProgress.getStatus();
    }

    @Override
    public int getProcessedCount() {
        return downloadProgress.getProcessedCount();
    }

    @Override
    public int getSuccessCount() {
        return downloadProgress.getSuccessCount();
    }

    @Override
    public int getFailureCount() {
        return downloadProgress.getFailureCount();
    }

    @Override
    public int getTotalCount() {
        return downloadProgress.getTotalCount();
    }

    /**
     * Note that this size is the sum of the PROVIDED sizes, and not the size of the resulting ZIP
     * (especially in the case of external URIs downloads where the size is unknown beforehand)
     *
     * @return the sum of all PROVIDED (the ones you set, this is not computed by the framework) sizes of processed DownloadFiles in bytes
     */
    @Override
    public long getTotalSize() {
        //
        return downloadProgress.getTotalSize();
    }

    @Override
    public String getFormattedTotalSize() {
        return UIHelper.getSizeLabel(getTotalSize(), request);
    }

    @Override
    public boolean isComplete() {
        return downloadProgress.isComplete();
    }

    @Override
    public int getProgress() {
        return downloadProgress.getProgress();
    }

    @Override
    public String getName() {
        if (downloadArtifact != null) {
            return downloadArtifact.getName();
        } else {
            return null;
        }
    }

    @Override
    public Collection<String> getSuccesses() {
        if (downloadArtifact != null) {
            return downloadArtifact.getSuccesses();
        } else {
            return Collections.emptyList();
        }
    }

    @Override
    public Collection<String> getFailures() {
        if (downloadArtifact != null) {
            return downloadArtifact.getFailures().keySet();
        } else {
            return Collections.emptyList();
        }
    }

    @Override
    public String getURI() {
        if (downloadArtifact != null && downloadArtifact.getBinaryURI() != null) {
            return downloadArtifact.getBinaryURI().toString();
        } else {
            return null;
        }
    }

    @Override
    public String getPath() {
        return "";
    }

    @Override
    public boolean isArchive() {
        return (getSuccessCount() + getFailureCount()) > 0;
    }
}
