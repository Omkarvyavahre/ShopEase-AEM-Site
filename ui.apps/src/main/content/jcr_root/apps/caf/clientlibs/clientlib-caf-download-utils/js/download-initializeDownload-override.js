(function($) {
    "use strict";

    // Constants from the original script
    const POLL_ENDPOINT = "/content/dam.downloadbinaries.json";
    const POLL_TIMEOUT = 1000;
    const MAX_ATTEMPTS = 10;

    // Reimplement private `poll` function
    function poll(downloadData, attempts) {

        setTimeout(function () {
            $.ajax({
                url: `${POLL_ENDPOINT}?downloadId=${downloadData.id}`,
                success: function(data) {
                    attempts++;

                    if (data.isComplete) {
                        for (let artifact of data.artifacts) {
                            downloadArtifact(downloadData.id, artifact.uri);
                        }
                        _hideCAFLoader();
                    } else if (attempts >= MAX_ATTEMPTS) {
                        storeDownloadId(downloadData);
                        _hideCAFLoader();
                        AssetShare.Messages.show("download-direct-zip-delay");
                    } else {
                        // Continue polling
                        poll(downloadData, attempts);
                    }
                },
                error: function(e) {
                    _hideCAFLoader();
                    console.error("Polling error:", e.responseJSON ? e.responseJSON.error : "Unknown error");
                },
                dataType: "json"
            });
        }, POLL_TIMEOUT);
    }

    // Reimplement private `storeDownloadId` function
    function storeDownloadId(downloadData) {
        if (AssetShare.Store.Download.addDownload(downloadData)) {
            AssetShare.Messages.show("download-add");
        } else {
            console.debug(`${downloadData.id} was not added to session storage`);
        }
    }

    // Reimplement private `downloadArtifact` function
    function downloadArtifact(downloadId, downloadUri) {
        // Trigger the download in a new window
        window.open(downloadUri, "_blank");

        // Remove downloadId from storage
        AssetShare.Store.Download.removeDownloadById(downloadId);
    }

    // Overwrite `initializeDownload` directly
    if (AssetShare && AssetShare.Download && typeof AssetShare.Download.initializeDownload === "function") {

        //const originalInitialize = AssetShare.Download.initializeDownload;

        AssetShare.Download.initializeDownload = function(form) {

            const $form = $(form);
            $.ajax({
                type: "POST",
                url: $form.attr("action"),
                data: $form.serialize(),
                success: function(data) {
                    if (data.id) {
                        // Start polling if polling is enabled
                        if ($form.data("asset-share-download-automatic")) {
                            //showCAFLoader();
                            poll(data, 0, function(downloadData) {
                                console.log("Polling complete for download ID:", downloadData.id);
                            });
                        } else {
                            // Track download ID in session storage
                            storeDownloadId(data);
                        }
                    }
                },
                error: function(e) {
                    _hideCAFLoader();
                    console.error("Error starting download:", e.responseJSON ? e.responseJSON.error : e.responseText || "Unknown error");
                }
            });
        };
    } else {
        console.error("AssetShare.Download or initializeDownload is not defined. Ensure the script is loaded after the library.");
    }

    // need to show the loader within the modal context, in order to clear from within the modal
    function _hideCAFLoader() {
        hideCAFLoader();
        showCAFLoader();
        hideCAFLoader();
    }
})(jQuery);
