(function(window, $document, Granite, $, Coral) {
    "use strict";

    var cafTagBasePath,mode;

    function showHideTagFields(mode) {
        if (mode == 'manual') {
            $('.js-cq-TagsPickerField').parent().removeClass("hide");
            $('.cafTagBasePath').parent().addClass("hide");
        } else if (mode == 'automatic') {
            $('.cafTagBasePath').parent().removeClass("hide");
            $('.js-cq-TagsPickerField').parent().addClass("hide");
        }
    }

    $(document).on('foundation-contentloaded', function(e) {

        mode = $('.cafTagMode coral-select-item:selected').val();
        showHideTagFields(mode);

        $('.cafTagMode', e.target).each(function(i, element) {
            Coral.commons.ready(element, function(component) {
                $(component).on("change", function(event) {
                    showHideTagFields(component.value);
                });
            });
        });
    });

    $(document).on('click','.cq-dialog-submit', function(e) {       
        cafTagBasePath = $('.cafTagBasePath').val();
        var componentPath = Granite.author.DialogFrame.currentDialog.editable.path;
        if(mode == 'automatic'){

            $.ajax({
	            url: '/conf/caf/services/caf-tags',
	            type: 'POST',
	            dataType: 'json',
	            cache: false,
	            data: {
	                componentPath: componentPath,
	                mode:mode,
	                cafTagBasePath: cafTagBasePath
	            },
	            success: function(response) {
	                if (response != "" || response != undefined) {
                        var responseJSON = response.tagJson;
                    }
	            }
	        });
        }
    });

})(window, $(document), Granite, Granite.$, Coral);