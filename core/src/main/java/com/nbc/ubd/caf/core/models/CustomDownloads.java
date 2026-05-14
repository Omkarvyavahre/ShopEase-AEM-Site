package com.nbc.ubd.caf.core.models;
import com.adobe.cq.dam.download.api.DownloadException;
import com.nbc.ubd.caf.core.ascextensions.CustomDownloadEntry;
import org.osgi.annotation.versioning.ConsumerType;

import java.util.List;

@ConsumerType
public interface CustomDownloads {

    /**
     * This model is adapted from a SlingHttpServletRequest object that must have a RequestParameters to indicate the requested DownloadProgresses to return.
     *
     * - downloadId: 1 or more request parameters of this name whose values are the allowed downloadIds to include in the result.
     *
     * @return a list of the DownloadEntries the user has requested and also has access to.
     * @throws DownloadException if unable to get a list of downloads, likely due to an issue getting the DownloadProgress
     */
    List<CustomDownloadEntry> getDownloads() throws DownloadException;
}