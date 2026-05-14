$(document).ready(function () {
  let ip_data = [];
  let asset_type_data = [];
  let maxRows = 8; // Maximum number of rows for user-specified ip

  const show_featured_ip = "show-featured-ip";
  const show_browse_by_asset_type = "show-browse-by-asset-type";
  const show_full_ip_list = "show-full-ip-list";
  const show_announcements = "show-announcements";

  const user_selected_featured_ip = "user-selected-featured-ip";
  const user_selected_asset_types = "user-selected-asset-types";
  const user_selected_ip = "user-selected-ip";

  const ip_placeholder = "IP Family or Property name";
  const asset_type_placeholder = "Asset type";

  async function startPrefs() {
    const prefsModel = await getPrefsFromAzure();

    $.each(prefsModel["all-ip-families"], function (key, item) {
      ip_data.push(item);
    });

    $.each(prefsModel["all-properties"], function (key, item) {
      ip_data.push(item);
    });

    $.each(prefsModel["all-asset-types"], function (key, item) {
      asset_type_data.push(item);
    });

    $.widget("custom.catcomplete", $.ui.autocomplete, {
      _create: function () {
        this._super();
        this.widget().menu(
          "option",
          "items",
          "> :not(.ui-autocomplete-category)"
        );
      },
      _renderMenu: function (ul, items) {
        var that = this,
          currentCategory = "";
        $.each(items, function (index, item) {
          var li;
          if (item.category !== currentCategory) {
            ul.append(
              "<li class='ui-autocomplete-category'>" + item.category + "</li>"
            );
            currentCategory = item.category;
          }
          li = that._renderItemData(ul, item);
          if (item.category) {
            li.attr("aria-label", item.category + " : " + item.label);
          }
        });
      },
    });

    if (prefsModel["preferences-model"]) {
      const prefs = prefsModel["preferences-model"]["userPreferences"];
      let hasFeaturedIPTags = false;
      let hasAssetTypeTags = false;
      let hasIPTags = false;
      let hasThemeMode = false;

      if (prefs && prefs.length > 0) {
        $.each(prefs, function (i, item) {
          const inputName = item.name.toLowerCase().replaceAll("_", "-");
          const inputField = document.getElementById(inputName);

          // toggle on/off preferences and tag selections
          if (inputField && inputField.type === "checkbox") {
            toggleInputs(inputField, item, inputName);
          } else if (inputField && $(inputField).hasClass("radio-buttons")) {
            setRadio(inputField, item, inputName);
          } else {
            if (inputName === user_selected_featured_ip) {
              hasFeaturedIPTags = applyTags(
                show_featured_ip,
                ip_placeholder,
                inputName,
                item
              );
            } else if (inputName === user_selected_asset_types) {
              hasAssetTypeTags = applyTags(
                show_browse_by_asset_type,
                asset_type_placeholder,
                inputName,
                item
              );
            }
            /* disabling results tile preference selections via commenting 07/31/2024
                        else if (inputName === user_selected_ip) {
                            hasIPTags = applyTags(show_full_ip_list, ip_placeholder, inputName, item);
                        }*/
          }
        });

        if (!hasFeaturedIPTags) {
          // Generate and append the initial property row to the tags container
          addIPRow(
            show_featured_ip,
            user_selected_featured_ip,
            ip_placeholder,
            1
          );
        }
        if (!hasAssetTypeTags) {
          // Generate and append the initial property row to the tags container
          addIPRow(
            show_browse_by_asset_type,
            user_selected_asset_types,
            asset_type_placeholder,
            1
          );
        }
        /* disabling results tile preference selections via commenting 07/31/2024
                if (!hasIPTags) {
                    // Generate and append the initial property row to the tags container
                    addIPRow(show_full_ip_list, user_selected_ip, ip_placeholder, 1);
                }*/
      } else {
        setDefaultState();
      }
    } else {
      setDefaultState();
    }

    $("#circle-loader").hide();
    $(".user-preferences").show();
  }

  function setDefaultState() {
    $("#" + show_featured_ip).prop("checked", true);
    $("#tags-container-" + show_featured_ip).show();
    addIPRow(show_featured_ip, user_selected_featured_ip, ip_placeholder, 1);

    $("#" + show_browse_by_asset_type).prop("checked", true);
    $("#tags-container-" + show_browse_by_asset_type).show();
    addIPRow(
      show_browse_by_asset_type,
      user_selected_asset_types,
      asset_type_placeholder,
      1
    );

    $("#" + show_full_ip_list).prop("checked", true);
    $("#" + show_announcements).prop("checked", true);
    /* disabling results tile preference selections via commenting 07/31/2024
                $('#show-full-ip-list').prop('checked', true);
                $('#tags-container-show-full-ip-list').hide();
                addIPRow(show_full_ip_list, user_selected_ip, ip_placeholder, 1);
                */
    $("#themeswitcher-dark-radio").prop("checked", true);
  }

  function toggleInputs(inputField, item, name) {
    inputField.checked = item.value === "on";

    if (inputField.checked) {
      $("#tags-container-" + name).show();

      if (name.endsWith("-list")) {
        $(inputField).parent().parent().parent().find(".user-tags").show();
      }
    } else {
      $("#tags-container-" + name).hide();

      if (name.endsWith("-list")) {
        $(inputField).parent().parent().parent().find(".user-tags").hide();
      }
    }
  }

  function setRadio(inputField, item, name) {
    $(inputField)
      .find("input")
      .each(function () {
        if ($(this).val() === item.value) {
          $(this).prop("checked", true);
        }
      });
  }

  function applyTags(div_id, placeholder, input_name, item) {
    let has_tags = false;
    const pref_title = input_name.toUpperCase().replaceAll("-", "_");
    const cat_data =
      div_id === show_browse_by_asset_type ? asset_type_data : ip_data;

    if (item.name === pref_title) {
      if (item.value) {
        const tags = item.value.split(",");
        $.each(tags, function (iTag, tagItem) {
          // get tag name from data object
          const dataItem = cat_data.find((x) => x.value === tagItem);
          if (dataItem) {
            addIPRow(div_id, input_name, placeholder, iTag + 1);
            $("#tag-" + input_name + (iTag + 1)).val(dataItem.label);
            $("#tagHidden-" + input_name + (iTag + 1)).val(dataItem.value);
            has_tags = true;
          }
        });
      }
    }

    return has_tags;
  }

  $("#user-preferences-submit-button").click(function () {
    $("#circle-loader-submit").removeAttr("style");

    $(".user-preferences input[type=checkbox]").each(function () {
      document.getElementById(this.id + "Hidden").disabled = this.checked;
    });

    setPrefsInAzure().then((r) => {
      // adjust theme selection settings
      $("#theme-selection")
        .find("input")
        .each(function () {
          if ($(this).prop("checked")) {
            // set body tag based on theme selection
            adjust_theme_on_body_tag($(this).attr("id"));

            // reset / set active state on theme switcher component
            let theme_button_id = "";
            if ($(this).attr("id").indexOf("light") !== -1) {
              theme_button_id = themeswitcher_id_light;
            } else if ($(this).attr("id").indexOf("dark") !== -1) {
              theme_button_id = themeswitcher_id_dark;
            }
            theme_switcher_set_active($("#" + theme_button_id));

            return false;
          }

          AssetShare.Messages.show("user-preferences-saved");
        });

      $("#circle-loader-submit").attr("style", "display:none");
    });
  });

  $(".user-preference-toggle-level1")
    .change(function () {
      const tagsDiv = $(this)
        .parent()
        .parent()
        .parent()
        .find(".tags-container");
      if (this.checked) {
        tagsDiv.show();
      } else {
        tagsDiv.hide();
      }
    })
    .change();

  $(".user-preference-toggle-level2")
    .change(function () {
      const addDiv = $(this).parent().parent().find(".user-tags");
      if (this.checked) {
        addDiv.show();
      } else {
        addDiv.hide();
      }
    })
    .change();

  // Add row button click handler
  $(".add-more").click(function (e) {
    e.preventDefault();

    let i = $(this).parent().find(".tag-row").length;
    // Check if maximum rows reached
    if (i === maxRows - 1) {
      $(this).hide();
    } else {
      $(this).show();
    }

    const div_id = $(this)
      .parent()
      .parent()
      .parent()
      .find(".option")
      .find(".user-preference-label")
      .attr("for");
    addIPRowByDivId(div_id, i + 1);
  });

  function addIPRowByDivId(div_id, i) {
    let name = "";
    let placeholder = "";

    if (div_id === show_featured_ip) {
      name = user_selected_featured_ip;
      placeholder = ip_placeholder;
    } else if (div_id === show_browse_by_asset_type) {
      name = user_selected_asset_types;
      placeholder = asset_type_placeholder;
    } else if (div_id === show_full_ip_list) {
      name = user_selected_ip;
      placeholder = ip_placeholder;
    }

    addIPRow(div_id, name, placeholder, i);
  }

  function setRemoveClick(name, i) {
    // Add row remove-button click handler

    $("#remove-" + name + i).click(function (e) {
      e.preventDefault();

      if ($("." + name).length > 1) {
        $("#pref-row-" + name + i).remove();
      } else {
        $("#tag-" + name + i).val("");

        if (name === user_selected_featured_ip) {
          $("#" + show_featured_ip + "-list").click();
        } else if (name === user_selected_asset_types) {
          $("#" + show_browse_by_asset_type + "-list").click();
        }
      }
    });
  }

  function addIPRow(div_id, name, placeholder, i) {
    const row =
      '<span id="pref-row-' +
      name +
      i +
      '" class="ui input left icon tag-row ' +
      name +
      '">' +
      '<input type="text" id="tag-' +
      name +
      i +
      '" name="' +
      name +
      '-tags-for-display-only[]" placeholder="' +
      placeholder +
      '">' +
      '<i class="search icon"></i>' +
      '<input type="hidden" id="tagHidden-' +
      name +
      i +
      '" name="' +
      name +
      '">' +
      '<span id="remove-' +
      name +
      i +
      '" class="remove-button">' +
      '<svg xmlns="http://www.w3.org/2000/svg" height="27px" viewBox="0 -960 960 960" width="27px" fill="#fff"><path d="M304.62-160q-26.85 0-45.74-18.88Q240-197.77 240-224.62V-720h-40v-40h160v-30.77h240V-760h160v40h-40v495.38q0 27.62-18.5 46.12Q683-160 655.38-160H304.62ZM680-720H280v495.38q0 10.77 6.92 17.7 6.93 6.92 17.7 6.92h350.76q9.24 0 16.93-7.69 7.69-7.69 7.69-16.93V-720ZM392.31-280h40v-360h-40v360Zm135.38 0h40v-360h-40v360ZM280-720v520-520Z"/></svg>' +
      "</span>" +
      "</div>";

    $("#tags-container-" + div_id)
      .find(".user-preference-tag-row")
      .append(row);

    const cat_data =
      div_id === show_browse_by_asset_type ? asset_type_data : ip_data;

    $("#tag-" + name + i).catcomplete({
      minLength: 1,
      source: cat_data,
      select: function (event, ui) {
        $("#tag-" + name + i).val(ui.item.label);
        $("#tagHidden-" + name + i).val(ui.item.value);
        return false;
      },
    });

    setRemoveClick(name, i);
  }

  startPrefs();
});
