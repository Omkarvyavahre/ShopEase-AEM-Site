package com.nbc.ubd.caf.core.ascextensions;

import com.adobe.cq.dam.download.api.DownloadProgress;
import com.day.cq.dam.commons.util.UIHelper;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import lombok.Getter;
import lombok.Setter;
import org.apache.sling.api.SlingHttpServletRequest;

import java.util.*;

@Getter
@Setter
public class CustomPlaceholderDownloadEntry implements CustomDownloadEntry {
    private final SlingHttpServletRequest request;
    private final String id;
    private int numSuccesses;
    private int numFailures;
    private DownloadProgress.Status status;
    private String url;
    private String path;
    private boolean archive;
    private Collection<String> successes;
    private Collection<String> failures;
    private long fileSizeInBytes;
    private String detailsPageUrl;
    private String thumbnailUrl;
    private boolean watermarked;
    private boolean showDownload;
    private boolean processDownloadAgain;
    private List<Map<String, String>> mappedMetadataItems;
    private String downloadRequestId;
    private String aemRequestId;
    private String userId;
    private String userEmail;
    private String userDisplayName;
    private String startDate;
    private String endDate;
    private boolean showRetry;

    public CustomPlaceholderDownloadEntry(SlingHttpServletRequest request, String userId, String userEmail, String userDisplayName, String id, String downloadRequestId, String aemRequestId, DownloadProgress.Status status, int totalFiles, String url, String path, String detailsPageUrl, String thumbnailUrl, boolean isWatermarked, boolean showDownload, boolean showRetry, boolean processDownloadAgain, String startDate, String endDate, JsonArray metadataItems) {
        this.id = id;
        this.status = status;
        this.request = request;
        this.url = url;
        this.path = path;
        this.detailsPageUrl = detailsPageUrl;
        this.thumbnailUrl = thumbnailUrl;
        this.watermarked = isWatermarked;
        this.showDownload = showDownload;
        this.processDownloadAgain = processDownloadAgain;
        this.downloadRequestId = downloadRequestId;
        this.aemRequestId = aemRequestId;
        this.userId = userId;
        this.userEmail = userEmail;
        this.userDisplayName = userDisplayName;
        this.startDate = startDate;
        this.endDate = endDate;
        this.showRetry = showRetry;

        // convert CAF json metadata to map for HTL (HTL can't parse json directly)
        mappedMetadataItems = parseJsonArrayToListOfStringsMap(metadataItems);

        if (DownloadProgress.Status.SUCCESSFUL.equals(status)) {
            numSuccesses = totalFiles;
            numFailures = 0;
        } else if (DownloadProgress.Status.FAILED.equals(status)) {
            numSuccesses = 0;
            numFailures = totalFiles;
        } else if (DownloadProgress.Status.PARTIALLY_SUCCESSFUL.equals(status)) {
            numSuccesses = (totalFiles / 2);
            numFailures = totalFiles - numSuccesses;
        } else if (DownloadProgress.Status.PROCESSING.equals(status)) {
            numSuccesses = 0;
            numFailures = 0;
        } else {
            numSuccesses = 0;
            numFailures = 0;
        }
    }

    /**
     * Recursively parses a Gson JsonObject into a Map.
     */
    private List<Map<String, String>> parseJsonArrayToListOfStringsMap(JsonArray jsonArray) {
        List<Map<String, String>> results = new ArrayList<>();

        for (JsonElement jsonElement : jsonArray) {

            Map<String, String> resultItem = new HashMap<>();

            if (jsonElement.isJsonObject()) {
                JsonObject jsonObj = jsonElement.getAsJsonObject();

                for (Map.Entry<String, JsonElement> entry : jsonObj.entrySet()) {
                    JsonElement value = entry.getValue();

                    if (value.isJsonArray()) {
                        resultItem.put(entry.getKey(), parseJsonArray(value.getAsJsonArray())); // Handle arrays
                    } else if (value.isJsonPrimitive()) {
                        resultItem.put(entry.getKey(), value.getAsString()); // Primitive values (e.g., String, Number)
                    } else if (value.isJsonNull()) {
                        resultItem.put(entry.getKey(), null); // Handle nulls
                    }
                }

                results.add(resultItem);
            }
        }

        return results;
    }

    /**
     * Parses a Gson JsonArray into a string representation, preserving the array format.
     */
    private String parseJsonArray(JsonArray jsonArray) {
        StringBuilder result = new StringBuilder();
        result.append("["); // Start the array representation

        for (int i = 0; i < jsonArray.size(); i++) {
            JsonElement element = jsonArray.get(i);

            if (element.isJsonPrimitive()) {
                result.append("\"").append(element.getAsString()).append("\""); // Add quotes around string values
            } else if (element.isJsonObject()) {
                // If an object exists in the array, convert it to a JSON string
                result.append(element.getAsJsonObject().toString());
            } else if (element.isJsonArray()) {
                // If a nested array exists, recursively process it
                result.append(parseJsonArray(element.getAsJsonArray()));
            } else {
                result.append("null"); // Handle null elements
            }

            // Add a comma if this is not the last element
            if (i < jsonArray.size() - 1) {
                result.append(",");
            }
        }

        result.append("]"); // End the array representation
        return result.toString();
    }

    @Override
    public String getId() {
        return id;
    }

    @Override
    public DownloadProgress.Status getStatus() {
        return status;
    }

    @Override
    public int getTotalCount() {
        return getSuccessCount() + getFailureCount();
    }

    @Override
    public long getTotalSize() {
        return fileSizeInBytes;
    }

    @Override
    public String getFormattedTotalSize() {
        return UIHelper.getSizeLabel(getTotalSize(), request);
    }

    @Override
    public int getProcessedCount() {
        return getSuccessCount() + getFailureCount();
    }

    @Override
    public int getProgress() {
        if (DownloadProgress.Status.PROCESSING.equals(status)) {
            return 0;
        }

        return 100;
    }

    @Override
    public String getName() {
        return id;
    }

    @Override
    public int getFailureCount() { return getFailures().size(); }

    @Override
    public int getSuccessCount() {
        return getSuccesses().size();
    }

    @Override
    public boolean isComplete() {
        return !DownloadProgress.Status.PROCESSING.equals(status);
    }

    @Override
    public Calendar getStarted() {
        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.MINUTE, -10);

        return calendar;
    }
    @Override
    public Calendar getFinished() {
        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.MINUTE, -1);

        return calendar;
    }

    @Override
    public String getURI() {
        return url;
    }

    @Override
    public boolean isArchive() {
        return archive;
    }
}


