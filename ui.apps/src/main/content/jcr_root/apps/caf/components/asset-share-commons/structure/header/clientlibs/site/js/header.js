$(document).ready(function() {

    function showDialog(uniqueName) {
        $("#global-terms-modal")
            .load(termsPagePath + ".html")
            .dialog({
                autoOpen: false,
                resizable: false,
                height: "auto", //$(window).height() * .5,
                width: $("#main").width() * 0.8,

                position: {
                    my: "center middle",
                    at: "center middle",
                    of: window,
                    collision: "none",
                },
                modal: true,
                closeOnEscape: false,
                open: function (event, ui) {
                    $(".ui-dialog-titlebar-close").hide();
                },
                beforeClose: function (event, ui) {
                    if ($(".caf-modal-agree .ui-dialog-titlebar-close").is(":focus")) {
                        //return false; // do not close dialog
                    }
                    return true; // close dialog
                },
                dialogClass: "caf-modal-agree",
                buttons: [
                    {
                        text: "Accept",
                        click: async function () {
                            setCookie(cookieKey, new Date());
                            $(".ui-dialog-titlebar-close").click();
                            await addAuditEntry();
                            hideCAFLoader();
                            return true;
                        },
                    },
                ],
            });

        $("#global-terms-modal").dialog("open");
        return false;
    }

    async function addAuditEntry() {
        await fetch(
            "/conf/caf/services/add-audit-entry?event=CAF-TERMS-ACCEPTED&asset-path=" +
            termsPagePath,
            {
                method: "POST",
                headers: {
                    Accept: "application/json",
                    "Content-Type": "application/json",
                },
            }
        );
    }

    // begin terms dialog
    const cookieKey = "caf-terms-accepted";
    const termsPagePath =
        "/content/asset-share-commons/en/actions/license/terms-conditions";

    const cookieValue = getCookie(cookieKey);

    if (null === cookieValue) {
        $("#global-terms-modal").appendTo("#main");
        showDialog("caf-agree-modal-id");
    }

    $('.language-menu a.item').on('click', function(e) {
        e.stopPropagation();
    });
    
});