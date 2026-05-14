package com.nbc.ubd.caf.core.ascextensions;

import com.adobe.cq.dam.download.api.DownloadProgress;
import org.osgi.annotation.versioning.ProviderType;

import java.util.Calendar;
import java.util.Collection;

@ProviderType
public interface CustomDownloadEntry {

    String getId();

    Calendar getStarted();

    Calendar getFinished();

    DownloadProgress.Status getStatus();

    int getProcessedCount();

    int getSuccessCount();

    int getFailureCount();

    int getTotalCount();

    long getTotalSize();

    String getFormattedTotalSize();

    boolean isComplete();

    int getProgress();

    /** These methods information about the first artifact of the DownloadProgress **/

    /**
     * @return the name
     */
    String getName();

    /**
     * @return a collection of the successful downloads
     */
    Collection<String> getSuccesses();

    /**
     * @return a collection of the failing downloads
     */
    Collection<String> getFailures();

    String getURI();

    String getPath();

    default boolean isArchive() { return true; }
}
