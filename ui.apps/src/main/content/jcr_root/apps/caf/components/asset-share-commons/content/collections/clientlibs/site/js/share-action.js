jQuery((function($, ns, semanticModal, licenseModal) {
    "use strict";

    var SHARE_URL = ns.Data.val("share-url"),
        SHARE_MODAL_ID = "share-modal";

    let collectionPaths = [];

    function asFormData() {
        var formData = new ns.FormData();

        collectionPaths.forEach(function(path) {
            formData.add("path", path.substring(path.indexOf("=") + 1));
        });

        // Set this to prevent odd placeholder injection when running on AEM Author; This will be a NOOP
        formData.add("wcmmode", "disabled");

        return formData;
    }

    function getShareModal(formDataOrAssetPath) {
        var formData = formDataOrAssetPath;

        if (typeof formDataOrAssetPath === 'string') {
            formData = new ns.FormData();
            formData.add("path", formDataOrAssetPath);
        }

        return {
            id: SHARE_MODAL_ID,
            url: SHARE_URL,
            data: formData.serialize(),
            options: {
                show: function(modal) {
                    modal.modal("show");
                }
            }
        };
    }

    function share(e) {
        e.preventDefault();
        e.stopPropagation();

        const form = $(this).closest('.folder').children('form').first()[0];

        const pathInputs = form.querySelectorAll("input[name='path']");

        collectionPaths = [];
        pathInputs.forEach(function(pathInputElement) {
            collectionPaths.push(pathInputElement.defaultValue);
        });

        semanticModal.show([getShareModal(asFormData())]);
    }

    $(document).ready(function() {

        /** REGISTER EVENTS **/
        $((function registerEvents() {
            $("body").on("click", ns.Elements.selector(["share-collection"]), share);
        }()));

    });

}(jQuery,
    AssetShare,
    AssetShare.SemanticUI.Modal,
    AssetShare.SemanticUI.Modals.LicenseModal,
    AssetShare.SemanticUI.Modals.ShareModal)));