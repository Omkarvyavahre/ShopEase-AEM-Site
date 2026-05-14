(function($, ns, semanticModal) {
    "use strict";

    if (AssetShare && AssetShare.SemanticUI && AssetShare.SemanticUI.Modals && AssetShare.SemanticUI.Modals.ShareModal) {

        const SHARE_BULK_BUTTON_ID = "caf-share-assets-bulk";

        let paths = [];

        // Save the original submit function
        // var originalSubmit = AssetShare.SemanticUI.Modals.ShareModal.submit;

        const clModal = AssetShare.SemanticUI.Modals.ShareModal;
        // Override the submit function
        clModal.submit = function(form) {

            paths = [];
            console.log("custom share modal submit function triggered");

            form = $(form);

            //show loader
            form.removeClass("cmp-modal-share__wrapper--initial").addClass("cmp-modal-share__wrapper--loading");

            const pathInputs = $(form).find('input[type="hidden"][name="path"]');
            pathInputs.each(function () {
                paths.push($(this).val());
            });

            $('.caf-required-text').empty();

            $.ajax({
                type: "POST",
                url: form.attr("action"),
                data: form.serialize(),
                success: function() {
                    form.delay(500).removeClass("cmp-modal-share__wrapper--loading").addClass("cmp-modal-share__wrapper--success");

                    // Async data layer invocation
                    invokeAssetShareDLE(paths, true);
                },
                error: function() {
                    form.delay(500).removeClass("cmp-modal-share__wrapper--loading").addClass("cmp-modal-share__wrapper--error");

                    // Async data layer invocation
                    invokeAssetShareDLE(paths, false);
                }
            });
        };

        // Unbind the original submit event
        $("body").off("submit", ns.Elements.selector(["share-modal"]));

        // Rebind the submit event with the overridden function
        $("body").on("submit", ns.Elements.selector(["share-modal"]), function(e) {
            var formEl = $(this);

            e.preventDefault();
            e.stopPropagation();

            if (formEl.form('is valid')) {
                AssetShare.SemanticUI.Modals.ShareModal.submit(formEl);
            }
        });

        // overlay getModal to allow it to accept an array of paths (by converting to form data before calling .modal)
        function getModal(formDataOrAssetPath) {
            if (Array.isArray(formDataOrAssetPath)) {
                let formData = new ns.FormData();
                $(formDataOrAssetPath).each(function(index) {
                    formData.add("path", formDataOrAssetPath[index]);
                });

                return clModal.modal(formData);
            }

            return clModal.modal(formDataOrAssetPath);
        }

        function share_bulk(e) {
            var shareModal;

            paths = [];

            $('.caf-cbx:checked').each(function() {
                paths.push(this.id.replace('cbx_', ''));
            });

            shareModal = getModal(paths);

            e.preventDefault();
            e.stopPropagation();

            semanticModal.show(shareModal);
        }

        /** Register Events **/
        $((function registerEvents() {
            $("body").on("click", ns.Elements.selector([SHARE_BULK_BUTTON_ID]), share_bulk);
        }()));

    } else {
        console.error("AssetShare.SemanticUI.Modals.ShareModal not found.");
    }

}(jQuery, AssetShare, AssetShare.SemanticUI.Modal));
