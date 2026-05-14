jQuery((function(ns, semanticModal, licenseModal, downloadService) {
    "use strict";

    AssetShare.SemanticUI.Modals.DownloadModal = (function () {
        const DOWNLOAD_URL = ns.Data.val("download-url"),
            DOWNLOAD_DIRECT = "asset-share-download-direct",
            DOWNLOAD_MODAL_ID = "download-modal",
            DOWNLOAD_BUTTON_ID = "download-asset-caf",
            DOWNLOAD_MODE_ASYNC = "data-asset-share-mode-async",
            DOWNLOAD_AVOID_ZIP = "data-asset-share-download-avoid-zip";

        let azureId = null;

        function getId() {
            return DOWNLOAD_MODAL_ID;
        }

        function getUrl() {
            return DOWNLOAD_URL;
        }

        function getModal(formDataOrAssetPath, licensed) {
            var formData = formDataOrAssetPath,
                downloadModal;

            if (typeof formDataOrAssetPath === 'string') {
                formData = new ns.FormData();
                formData.add("path", formDataOrAssetPath);
            }

            downloadModal = {
                id: DOWNLOAD_MODAL_ID,
                url: DOWNLOAD_URL,
                data: formData.serialize(),
                options: {
                    // Download modal's beforeShow(..) has code to ensure that any previous modals are closed before opening the download window, specifically for the case of the Direct Download
                    beforeShow: function(htmlResponse, modalTracker) {
                        var modal = $("<div>" + htmlResponse + "</div>").find(ns.Elements.selector(getId()));
                        if($(modal).data(DOWNLOAD_DIRECT)) {
                            for(var modalId of modalTracker) {
                                if(modalId !== licenseModal.id()) {
                                    ns.Elements.element(modalId).modal('hide');
                                }
                            }
                        }
                    },
                    show: function(modal) {
                        // Direct download enabled
                        if($(modal).data(DOWNLOAD_DIRECT)) {
                            if(licensed) {
                                // manually submit the download AFTER license approved clicked
                                $("body").on("click", ns.Elements.selector([licenseModal.id(), licenseModal.acceptId()]), function (e) {
                                    $(modal).submit().remove();
                                });
                            } else {
                                $(modal).submit().remove();
                            }
                        } else { //normal download modal
                            if(licensed) {
                                // open download modal when license modal accepted
                                modal.modal("attach events", ns.Elements.selector([licenseModal.id(), licenseModal.acceptId()]));
                            } else {
                                // regular modal
                                modal.modal('show');
                            }
                        }
                    }
                }
            };

            return downloadModal;
        }

        /*        function download(e) {
                    var path = ns.Data.attr(this, "asset"),
                        license = ns.Data.attr(this, "license"),
                        downloadModal = getModal(path, license);
        caf.modals.multicollections
                    e.preventDefault();
                    e.stopPropagation();

                    if (license && licenseModal.modal(path)) {
                        semanticModal.show([licenseModal.modal(path), downloadModal]);
                    } else {
                        semanticModal.show([downloadModal]);
                    }
                }
        */

        async function cafDownloadFile(e) {
            e.preventDefault();
            e.stopPropagation();

            _showDimmer();

            var path = ns.Data.attr(this, "asset");
            var downloadId = ns.Data.attr(this, "download-id");
            var uInfo = ns.Data.attr(this, "u");

            let requestedPaths = [];
            requestedPaths.push(path);

            await downloadMulti(requestedPaths, false, downloadId, uInfo);
        }


        async function cafSelectAllDownload(e) {
            e.preventDefault();
            e.stopPropagation();

            _showDimmer();

            let requestedPaths = [];

            $('.caf-cbx').each(function (index) {

                const checked = $(this).prop('checked');

                if (checked) {

                    let path = $(this).attr('id').replace('cbx_', '');
                    requestedPaths.push(path);

                }
            });

            await downloadMulti(requestedPaths, false);
        }

        async function cafCartDownload(e) {
            e.preventDefault();
            e.stopPropagation();

            _showDimmer();

            let requestedPaths = [];

            const pathInputs = $("tr[data-asset-share-id='asset']");

            $(pathInputs).each(function () {
                requestedPaths.push($(this).attr("data-asset-share-asset"));
            });

            // data layer collection download event
            invokeCollectionsOrCartDownloadAllDLE(requestedPaths, 'cart');

            await downloadMulti(requestedPaths, true);
        }

        async function cafCollectionDownload(e) {
            e.preventDefault();
            e.stopPropagation();

            _showDimmer();

            let requestedPaths = [];

            const pathInputs = $(this).closest('.caf-collection').find("input[name='path']");

            $(pathInputs).each(function () {
                requestedPaths.push($(this).prop('defaultValue'));
            });

            // data layer collection download event
            invokeCollectionsOrCartDownloadAllDLE(requestedPaths, 'collection');

            await downloadMulti(requestedPaths, false);
        }

        async function downloadMulti(requestedPaths, isModal, downloadId = null, uInfo = null) {

            const resp = await checkDownloads(requestedPaths, ns, AssetShare, downloadId, uInfo);
            azureId = resp.id;
            requestedPaths = resp.paths;
            const stopDimmer = resp.stopDimmer;

            if (requestedPaths.length > 0) {

                var formData = new ns.FormData();

                requestedPaths.forEach(function(path) {
                    formData.add("path", path.substring(path.indexOf("=") + 1));
                });

                // Set this to prevent odd placeholder injection when running on AEM Author; This will be a NOOP
                formData.add("wcmmode", "disabled");

                var license = ns.Data.attr(this, "license"),
                    downloadModal = getModal(formData, license);

                semanticModal.show([downloadModal]);
            }

            if (stopDimmer) {
                if (isModal) {
                    _hideDimmer('.cmp-modal-cart');
                }
                else {
                    _hideDimmer();
                }
            }
        }

        /**
         * Show a loading dimmer during polling
         */
        function _showDimmer() {
            let phrases = [
                'Preparing download',
                'Checking permissions',
                'Please wait'
            ];
            showCAFLoader(phrases);
        }

        /**
         * Hide the loading dimmer
         */
        function _hideDimmer() {
            hideCAFLoader();
        }

        $(document).ready(function() {

            /** REGISTER EVENTS WHEN DOCUMENT IS READY **/
            $((function registerEvents() {

                // register the download button click on cards
                // commented to enable custom CAF downloads check
                // $("body").on("click", ns.Elements.selector([DOWNLOAD_BUTTON_ID]), download);
                $("body").on("click", ns.Elements.selector([DOWNLOAD_BUTTON_ID]), cafDownloadFile);

                // intercept async download submission
                $("body").off("submit", "[" + DOWNLOAD_AVOID_ZIP + "=\"true\"]").on("submit", "[" + DOWNLOAD_AVOID_ZIP + "=\"true\"]", (e) => {
                    e.preventDefault(); // Prevent the default form submission
                    e.stopPropagation(); // Stop the event from bubbling up the DOM tree
                    const formEl = e.target;

                    const renditionNames = [...formEl.querySelectorAll('input[type="checkbox"][name="renditionName"]:checked')].map((checkbox) => checkbox.value);
                    const assetPaths = [...formEl.querySelectorAll('input[name="path"]')].map((input) => input.value);

                    if (renditionNames.length === 1 && assetPaths.length === 1) {
                        // Set the form's method and action
                        formEl.method = 'GET';
                        formEl.action = assetPaths[0] + '.renditions/' + renditionNames[0] + '/download/asset.rendition';
                        formEl.submit();
                    }
                });

                // intercept async download submission
                // This must be registered after the above handler to ensure this is called second (after the form method is changed)
                $("body").off("submit", "[" + DOWNLOAD_MODE_ASYNC + "=\"true\"]").on("submit", "[" + DOWNLOAD_MODE_ASYNC + "=\"true\"]", async (e) => {
                    var formEl = $(e.target);

                    // GET indicates this is a single asset download and not a zip, so make sure this is a POST
                    if (formEl.form('is valid') && e.target.method === 'post') {
                        e.preventDefault();
                        e.stopPropagation();

                        // add CAF azure id to form
                        $('<input>')
                            .attr('type', 'hidden')
                            .attr('name', 'azureId')
                            .val(azureId)
                            .appendTo(formEl);

                        downloadService.initializeDownload(formEl);
                    }
                });

                // select all download button click
                $('#caf-selectall-action-download').on("click", cafSelectAllDownload);

                // download cart button click
                $("body").on("click", ns.Elements.selector(["download-cart-caf"]), cafCartDownload);

                // download collection button click
                $("body").on("click", ns.Elements.selector(["download-collection"]), cafCollectionDownload);

            }()));
        });

        return {
            id: getId,
            url: getUrl,
            modal: getModal,
            download: cafDownloadFile
        };
    }());
}(AssetShare,
    AssetShare.SemanticUI.Modal,
    AssetShare.SemanticUI.Modals.LicenseModal,
    AssetShare.Download)));