jQuery((function($, ns, messages, semanticModal) {
    "use strict";

    $(document).ready(function() {
        AssetShare.SemanticUI.Modals.MultiCollectionsModal = (function () {
            var MULTICOLLECTIONS_URL = ns.Data.val("assetsharecollections-url"),
                MULTICOLLECTIONS_MODAL_ID = "add-to-usercollection-modal",
                MESSAGE_COLLECTIONS_ADD_ASSET = "collections-asset-added",
                MESSAGE_COLLECTIONS_ADD_ASSETS = "collections-assets-added",
                MESSAGE_COLLECTIONS_REMOVE = "collections-remove",
                WHEN_ASSETSHARECOLLECTIONS_UPDATED = "multicollections-updated",
                MESSAGE_COLLECTIONS_FULL_BYTES = "collections-full-bytes";

            let assetPath, collectionName, addRemoveAssetAction;
            let assetPaths = [];

            $(document).on('focus', '#collections-list', function (e) {
                collectionName = $("#collections-list").val();

                $('.results-loader').removeAttr('style');
                $('.results-loader').hide();
            });

            $(document).on('change', '#collections-list', function (e) {
                e.preventDefault();
                collectionName = $("#collections-list").val();
                if (collectionName == 'new') {
                    if ($('#new-collection').value == undefined || $('#new-collection').value == null || $('#new-collection').value == "") {
                        $('#collectionSubmit').prop('disabled', true);
                    } else {
                        $('#collectionSubmit').prop('disabled', false);
                    }
                    $("#collection-naming").show();
                    $("#new-collection").focus();
                    $('#new-collection').keyup(function () {
                        collectionName = this.value;
                        if (this.value == undefined || this.value == null || this.value == "") {
                            $('#collectionSubmit').prop('disabled', true);
                        } else {
                            $('#collectionSubmit').prop('disabled', false);
                        }
                    });
                } else {
                    $("#collection-naming").hide();
                    $('#new-collection').val(undefined);
                    $('#collectionSubmit').prop('disabled', false);
                    collectionName = $("#collections-list").val();
                }
            });

            $(document).on('keydown', '#collections-list', function (e) {
                if (e.keyCode === 13) {
                    $("#collectionSubmit").click();
                    return false;
                }
            });

            $(document).on('keydown', '#new-collection', function (e) {
                if (e.keyCode === 13) {
                    e.preventDefault();
                    $("#collectionSubmit").click();
                }
            });

            $(document).on('click', '.submitBtn', function (e) {

                e.preventDefault();

                if (/^[A-Za-z0-9 ]*$/.test($("#new-collection").val())) {
                    $(".collections-close").click();

                    $('#circle-loader').show();

                    $.ajax({
                        url: '/conf/caf/services/user-multi-collection-list',
                        type: 'post',
                        dataType: 'json',
                        traditional: true,
                        data: {
                            collectionName: collectionName,
                            addRemoveAssetAction: addRemoveAssetAction,
                            assetPath: (assetPaths.length === 0 ? assetPath : assetPaths)
                        },
                        async: true,
                        cache: false,
                        success: function (response) {
                            if (response != null && response != "" && response != "error" && response != undefined) {

                                if (response['max-bytes-exceeded']) {
                                    messages.show(MESSAGE_COLLECTIONS_FULL_BYTES)
                                }
                                else {
                                    messages.show(assetPaths.length === 0 ? MESSAGE_COLLECTIONS_ADD_ASSET : MESSAGE_COLLECTIONS_ADD_ASSETS);
                                }

                                $('#circle-loader').hide();

                                invokeAddToCollectionsDLE(addRemoveAssetAction, (assetPaths.length === 0 ? [assetPath] : assetPaths), !response['max-bytes-exceeded']);
                                return response.imageList;

                            }
                        },
                        error: function (response) {
                            alert(Granite.I18n.get('There was a problem with your request. Please try again.'));

                            $('#circle-loader').hide();

                            invokeAddToCollectionsDLE(addRemoveAssetAction, (assetPaths.length === 0 ? [assetPath] : assetPaths), false);
                            return [];
                        }
                    });


                } else {
                    $('#collection-naming-error').show();
                }

                return false;

            });

            function getModal() {

                $('.results-loader').attr('style', 'z-index: 3;position: absolute;left: 50%;');
                $('.results-loader').show();

                return {
                    id: MULTICOLLECTIONS_MODAL_ID,
                    url: MULTICOLLECTIONS_URL,
                    options: {}
                };
            }

            function show(e) {
                e.preventDefault();
                e.stopPropagation();

                assetPaths = [];

                semanticModal.show([getModal()]);

                assetPath = ns.Data.attr(this, "asset");
                addRemoveAssetAction = ns.Data.attr(this, "action");
            }

            function showMulti(e) {
                e.preventDefault();
                e.stopPropagation();

                assetPaths = [];

                semanticModal.show([getModal()]);

                $('.caf-cbx').each(function (index) {
                    const checked = $(this).prop('checked');
                    if (checked) {
                        assetPaths.push($(this).attr('id').replace('cbx_', ''));
                    }
                });
                addRemoveAssetAction = "add-to-usercollection";
            }

            $(document).ready(function () {

                /** REGISTER EVENTS **/
                $((function registerEvents() {
                    $('body').on('click', '.add-to-usercollection', show);

                    $('body').on('click', '#caf-selectall-action-addtocollection', showMulti);
                }()));

                // starting functions
                setCollectionName();
                setRemoveCollectionOrItemClick();
                setCancelClick();

            });

            return {
                show: show
            };
        }());
    });

}(jQuery,
    AssetShare,
    AssetShare.Messages,
    AssetShare.SemanticUI.Modal
)));


function setCollectionName() {

    const cnVar = 'collectionName';
    const urlParams = new URLSearchParams(window.location.search);
    const param_cn = urlParams.get(cnVar);
    const cnId = 'caf-search-collectionname';

    if (param_cn !== null) {
        let form = $('.results-form')[0];
        $('<input>').attr({
            type: 'hidden',
            name: cnVar,
            value: param_cn,
            form: form.id,
            id: cnId
        }).appendTo(form);

        $('#' + cnId).attr("data-asset-share-id", "collectionName");
        $('#' + cnId).attr("data-asset-share-search-actions", "all");
    }
}

function azureDeleteRemoveFromColl(collectionName, addRemoveAssetAction, assetPaths){
    $.ajax({
        url: '/conf/caf/services/user-multi-collection-list',
        type: 'post',
        dataType: 'json',
        traditional: true,
        data: {
            collectionName: collectionName,
            addRemoveAssetAction: addRemoveAssetAction,
            assetPath: assetPaths[0]
        },
        async: true,
        cache: false,
        success: function(response) {
            if (response != null && response !== "" && response !== "error" && response !== undefined) {

                let message_key = '';
                if (addRemoveAssetAction === 'delete-usercollection') {
                    message_key = 'collections-collection-deleted';
                }
                else if (addRemoveAssetAction === 'remove-from-usercollection') {
                    message_key = 'collections-asset-removed';
                }

                AssetShare.Messages.show(message_key);

                invokeRemoveFromOrDeleteCollection(assetPaths, addRemoveAssetAction, true);

                window.location.reload();

                return response.imageList;
            }
        },
        error: function(response) {
            invokeRemoveFromOrDeleteCollection(assetPaths, addRemoveAssetAction, false);

            alert(Granite.I18n.get('There was a problem updating the collection. Please try again.'));
            return [];
        }
    });
}

function setRemoveCollectionOrItemClick() {

    // set click for delete collection / remove from collection actions
    $(".delete-usercollection, .remove-from-usercollection").click(function(e) {
        e.preventDefault();

        let collectionName, addRemoveAssetAction, assetPaths;

        collectionName = $(this).attr('name');

        if (!collectionName) {
            const params = new Proxy(new URLSearchParams(window.location.search), {
                get: (searchParams, prop) => searchParams.get(prop),
            });
            collectionName = params.collectionName;
        }

        addRemoveAssetAction = $(this).data('asset-share-action');

        if (addRemoveAssetAction === 'delete-usercollection') {
            const stringPaths = $(this).closest('.action-buttons').find('.caf-collection-download-button').attr('name');
            if (stringPaths) {
                assetPaths = stringPaths.split(',');
            }
        }
        else if (addRemoveAssetAction === 'remove-from-usercollection') {
            assetPaths = [];
            assetPaths.push($(this).data('asset-share-asset'));
        }

        azureDeleteRemoveFromColl(collectionName, addRemoveAssetAction, assetPaths);
    });

}

function setCancelClick() {

    $(document).on('click', '#collectionClose', function(e) {
        $(".collections-close").click();
    });

}