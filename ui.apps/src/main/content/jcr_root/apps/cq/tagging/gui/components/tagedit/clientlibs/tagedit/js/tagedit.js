(function (window, document, Granite, $) {
    "use strict";

    const selected = {};
    let formInitialized = false;

    // Main init
    $(document).on("foundation-contentloaded", function () {
        if (formInitialized) return;
        formInitialized = true;

        // Hide default language taglist
        $("#tagedit-settings-languagepicker .coral-TagList").remove();
        const requestPath = $(".foundation-content-path").data("foundationContentPath");

        // Prefill tag data
        $.ajax({
            type: "GET",
            url: `${requestPath}.json?_ck=${Date.now()}`,
            contentType: "application/json"
        }).done((res) => {
            // Basic fields
            $("#tagtitle").val(res["jcr:title"]);
            $("#tagdescription").val(res["jcr:description"]);
            $("#caftagbanner").val(res["caf-tag-banner-image"]);
            $("#caftagthumbnail").val(res["caf-tag-thumbnail-image"]);
            $("#caf-tag-suggested-boost").val(res["caf-tag-suggested-boost"]);

            // Handle localized titles
            Object.keys(res).forEach((key) => {
                if (key.startsWith("jcr:title.")) {
                    const lang = key.substring("jcr:title.".length);
                    handleAdd(lang, res[key]);
                }
            });

            // Wait until AEM’s foundation adapters are ready
            onFieldReady("#caf-tag-featuredassets", (el) =>
                populateMultifield("caf-tag-featuredassets", res["caf-tag-featuredassets"])
            );
            onFieldReady("#caf-tag-synonyms", (el) =>
                populateMultifield("caf-tag-synonyms", res["caf-tag-synonyms"])
            );
            onFieldReady("#caf-tag-examples", (el) =>
                populateMultifield("caf-tag-examples", res["caf-tag-examples"])
            );
            onFieldReady("#caf-tag-usecases", (el) =>
                populateMultifield("caf-tag-usecases", res["caf-tag-usecases"])
            );
        });

        // Event handlers for language add/remove
        $(document).on("selected", function (e) {
            e.preventDefault();
            const newList = e.selected;
            for (const lang of newList) {
                if (!selected[lang]) {
                    handleAdd(lang, null);
                    break;
                }
            }
        });

        $(document).on("click", ".tag-added-language-remove-button", function () {
            const $langDiv = $(this).closest(".tag-added-language");
            const lang = $langDiv.data("lang");
            selected[lang] = false;

            const $select = $(".tag-languages-select");
            const cur = $select.data("select").getValue();
            $select.data("select").setValue(cur.filter((x) => x !== lang));
            $langDiv.remove();
        });

        // Form submit handler
        const wizard = $("form#tag-edit-form");
        wizard.on("submit", function (e) {
            e.preventDefault();
            submit(wizard);
        });
    });

    // ===== Helper: Wait until AEM foundation-field API is ready =====
    function onFieldReady(selector, callback) {
        const tryInit = () => {
            const el = document.querySelector(selector);
            if (!el) return false;
            const api = $(el).adaptTo("foundation-field");
            if (api) {
                callback(el, api);
                return true;
            }
            return false;
        };
        const interval = setInterval(() => {
            if (tryInit()) clearInterval(interval);
        }, 200);
    }

    // ===== Helper: Handle localized title add/remove =====
    function handleAdd(lang, val) {
        const langEl = document.getElementsByClassName(lang)[0];
        if (!langEl) {
            selected[lang] = false;
            return;
        }
        selected[lang] = true;
        const fieldName = `./jcr:title.${lang}`;
        const safeVal = val ? CQ.shared.XSS.getXSSValue(val) : "";
        const markup =
            `<div class="tag-added-language" data-lang="${lang}">` +
            `<div class="coral-Form-fieldlabel tag-added-language-label">${langEl.text}</div>` +
            `<input class="coral-Textfield tag-added-language-textfield" name="${fieldName}" value="${safeVal}">` +
            `<button type="button" class="coral-Button coral-Button--secondary coral-Button--square tag-added-language-remove-button">` +
            `<i class="coral-Icon coral-Icon--sizeS coral-Icon--minus"></i></button></div>`;
        $("#tag-selected-languages").append(markup);
    }

    // ===== Submit with multifield normalization =====
    function submit(wizard) {
        const ui = $(window).adaptTo("foundation-ui");
        const cancel = wizard.find('[data-foundation-wizard-control-action="cancel"]');
        const foundationContentPath = $(".foundation-content-path").data("foundationContentPath");
        let data = wizard.serialize();

        Object.keys(selected).forEach((key) => {
            if (!selected[key]) data += `&./jcr:title.${key}@Delete`;
        });

        // Ensure multifields always save as arrays
        wizard.find("coral-multifield").each(function () {
            const mfName = $(this).data("granite-coral-multifield-name");
            if (!mfName) return;

            const $inputs = $(this).find(`input[name='${mfName}']`);
            const $deleteMarker = $(this).find(`input[name='${mfName}@Delete']`);
            // Remove the delete marker if any values exist
            if ($inputs.length > 0) {
                $deleteMarker.remove();
            }
        });

        $.ajax({
            type: wizard.prop("method"),
            url: foundationContentPath,
            data: data,
            processData: true,
            contentType: wizard.prop("enctype")
        })
            .done(() => {
                ui.prompt("Success", "Tag Edited Successfully", "success", [{ id: "ok", text: "OK" }], () => {
                    window.location = cancel.prop("href");
                });
            })
            .fail(() => {
                ui.prompt("Error", "Failed to edit tag", "error", [{ id: "close", text: "Close" }], () => {
                    window.location = cancel.prop("href");
                });
            });
    }

    // ===== Populate Multifield =====
    function populateMultifield(fieldId, values) {
        if (!values) return;
        if (!Array.isArray(values)) values = [values];
        values = values.filter((v) => v);

        const multifieldEl = document.querySelector(`#${fieldId}`);
        if (!multifieldEl) return;

        Coral.commons.ready(multifieldEl, () => {
            // Clear existing entries
            while (multifieldEl.items.length > 0) multifieldEl.items.first().remove();

            const template = multifieldEl.querySelector("template[coral-multifield-template]");
            if (!template) return;

            values.forEach((val) => {
                const item = new Coral.Multifield.Item();
                const content = document.importNode(template.content, true);
                item.appendChild(content);
                multifieldEl.items.add(item);

                // Try to find either autocomplete or textfield
                const autocomplete = item.querySelector("foundation-autocomplete");
                const textfield = item.querySelector("input[is='coral-textfield'], input.coral-Textfield");

                if (autocomplete) {
                    Coral.commons.ready(autocomplete, () => {
                        const api = $(autocomplete).adaptTo("foundation-field");
                        if (api && api.setValue) {
                            api.setValue(val);
                            $(autocomplete).trigger("change").trigger("foundation-field-change");
                        } else {
                            const input = document.createElement("input");
                            input.type = "hidden";
                            input.name = `./${fieldId}`;
                            input.value = val;
                            autocomplete.appendChild(input);
                        }
                    });
                } else if (textfield) {
                    // Simple textfield case (Synonyms, Examples, etc.)
                    textfield.value = val;
                }
            });
        });
    }


    // ===== Focus Suppression (unchanged) =====
    function withFocusSuppressed(fn, done) {
        const originalFocus = HTMLElement.prototype.focus;
        const el = document.scrollingElement || document.documentElement;
        const prevAnchor = el.style.overflowAnchor;
        el.style.overflowAnchor = "none";
        const startTop = el.scrollTop;

        HTMLElement.prototype.focus = function () {
            try {
                return originalFocus.call(this, { preventScroll: true });
            } catch {
                return originalFocus.call(this);
            }
        };

        try {
            fn();
        } finally {
            setTimeout(() => {
                el.scrollTop = startTop;
                el.style.overflowAnchor = prevAnchor || "";
                HTMLElement.prototype.focus = originalFocus;
                if (done) done();
            }, 0);
        }
    }
})(window, document, Granite, Granite.$);
