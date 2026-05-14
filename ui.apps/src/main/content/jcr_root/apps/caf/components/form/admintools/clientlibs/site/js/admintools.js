$(document).ready(function () {

  const phrases = getAdminToolPhrases();

  $(".admin-tool").on("click", function (navFlag) {

    clearAll();

    const formContainer = $("#" + navFlag.currentTarget.dataset.modal);
    $("form").addClass("hidden");
    formContainer.removeClass("hidden");
    $(formContainer).find(".modal-header").text(navFlag.currentTarget.dataset.modalTitle);
    $(formContainer).modal("show");

  });

  let whichbutton = '';
  let currentGrid = null;

  // date pickers
  $(".datepicker").datepicker();

  // select box
  $("select").on("click", function () {
    $(this).parent(".select-box").toggleClass("open");
  });

  $(document).mouseup(function (e) {
    let container = $(".select-box");

    if (container.has(e.target).length === 0) {
      container.removeClass("open");
    }
  });

  $("select").on("change", function () {
    let selection = $(this).find("option:selected").text(),
        labelFor = $(this).attr("id"),
        label = $("[for='" + labelFor + "']");
    label.addClass("selected");
    labelDesc = label.find(".label-desc");
    labelDesc.html(selection);
    labelDesc.addClass("selected");
  });

  // validation
  (function () {
    "use strict";

    const azureAction = async (form) => {
      clearAll();

      let valid = false;
      valid = checkEmail();
      valid = checkFirstName() ? valid : false;
      valid = checkLastName() ? valid : false;

      if (valid) {
        showAdminToolsModal();

        const action = $('input[name=action]:checked', form).val();

        const formBody = new FormData();
        formBody.append("email", form.querySelector("#email").value);
        formBody.append(
            "givenName",
            form.querySelector("#firstname").value
        );
        formBody.append(
            "familyName",
            form.querySelector("#lastname").value
        );
        formBody.append("action", action);

        formBody.append("hostname", location.hostname);

        const response = await fetch("/conf/caf/services/utils", {
          method: "POST",
          body: formBody,
        });
        const responseJson = await response.json();

        let submittedText;
        const submittedDiv = form.querySelector('.submitted');

        if (responseJson.success) {
          if (action === "azure-create-account") {
            submittedText =
                "Success. Message:<br/>" +
                responseJson.msg +
                "<br />&nbsp;<br />";
          } else if (action === "azure-reset-mfa") {
            submittedText =
                "Account 2FA reset successfully. Message:<br/>" +
                responseJson.msg +
                "<br />&nbsp;<br />";
          }

          //let button = form.querySelector(".nbu-btn");
          $(submittedDiv).removeClass("red");
          //$(button).addClass("hidden");
        } else {
          submittedText = "Error: " + responseJson.msg + "<br />&nbsp;<br>";

          $(submittedDiv).addClass("red");
        }

        $(submittedDiv).html(submittedText);
        $(submittedDiv).removeClass("hidden");

        hideAdminToolsModal();
      }
    };

    const pathAction = async (form) => {
      clearAll();

      const action = $('input[name=action]:checked', form).val();
      whichbutton = action;

      let valid = false;
      valid = checkPath();

      if (valid) {
        showAdminToolsModal();

        const formBody = new FormData();
        formBody.append("path", form.querySelector("#path").value);
        formBody.append("action", action);
        formBody.append(
            "startdate",
            form.querySelector("#path-startdate").value
        );
        formBody.append(
            "enddate",
            form.querySelector("#path-enddate").value
        );

        const response = await fetch("/conf/caf/services/utils", {
          method: "POST",
          body: formBody,
        });
        const responseJson = await response.json();

        if (action === "path-downloads") {
          currentGrid = $("#jsGrid-pathManagement");

          currentGrid.jsGrid({
            width: "100%",

            inserting: false,
            editing: false,
            sorting: true,
            paging: false,

            data: responseJson.hits,

            fields: [
              { name: "Path", type: "text", width: "auto" },
              { name: "Time", type: "text", width: "auto" },
              { name: "UserId", type: "text", width: "auto" },
            ],
          });
        } else if (
            action === "path-permissions-author" ||
            action === "path-permissions-publish"
        ) {
          currentGrid = $("#jsGrid-pathManagement");

          currentGrid.jsGrid({
            width: "100%",

            inserting: false,
            editing: false,
            sorting: true,
            paging: false,

            data: responseJson.cugs,

            fields: [
              { name: "path", title: "Path", type: "text", width: "auto" },
              {
                name: "cug",
                title: "Closed User Group",
                type: "text",
                width: "auto",
              },
              { name: "type", title: "Type", type: "text", width: "auto" },
            ],
          });
        }

        JSONToCSVConvertor(
            $("#jsGrid-pathManagement").jsGrid("option", "data"),
            "path",
            true
        );

        /* if($("#jsgrid-pathManagement-export").length === 0) {
                    $("<div><a id='jsgrid-pathManagement-export' class='export-csv'>Export to CSV</div>").insertBefore("#jsGrid-pathManagement");

                    document.querySelector('#jsgrid-pathManagement-export').addEventListener('click', function() {
                        JSONToCSVConvertor($("#jsGrid-pathManagement").jsGrid("option", "data"), "path",true);
                    });
                } */

        currentGrid.jsGrid("sort", 0);

        hideAdminToolsModal();
      }
    };

    const userAction = async (form) => {
      clearAll();

      const action = $('input[name=action]:checked', form).val();
      whichbutton = action;

      let valid = false;
      valid = checkUserId();

      if (valid) {
        showAdminToolsModal();

        let doGrid = true;

        const userid = form.querySelector("#userid").value;
        const startdate = form.querySelector("#user-startdate").value;
        const enddate = form.querySelector("#user-enddate").value;

        const formBody = new FormData();
        formBody.append("userid", userid);
        formBody.append("action", action);
        formBody.append("startdate", startdate);
        formBody.append("enddate", enddate);

        const response = await fetch("/conf/caf/services/utils", {
          method: "POST",
          body: formBody,
        });
        const responseJson = await response.json();

        if (action === "user-downloads") {
          currentGrid = $("#jsGrid-userManagement");

          currentGrid.jsGrid({
            width: "100%",

            inserting: false,
            editing: false,
            sorting: true,
            paging: false,

            data: responseJson.hits,

            fields: [
              { name: "Path", type: "text", width: "auto" },
              { name: "Time", type: "text", width: "auto" },
              { name: "UserId", type: "text", width: "auto" },
            ],
          });
        } else if (
            action === "user-permissions-author" ||
            action === "user-permissions-publish"
        ) {
          currentGrid = $("#jsGrid-userManagement");

          currentGrid.jsGrid({
            width: "100%",

            inserting: false,
            editing: false,
            sorting: true,
            paging: false,

            data: responseJson.allowedPaths,

            fields: [
              { name: "path", title: "Path", type: "text", width: "auto" },
            ],
          });
        } else if (
            action === "user-groups-author" ||
            action === "user-groups-publish"
        ) {
          currentGrid = $("#jsGrid-userManagement");

          currentGrid.jsGrid({
            width: "100%",

            inserting: false,
            editing: false,
            sorting: true,
            paging: false,

            data: responseJson.groupsUserIsIn,

            fields: [
              {
                name: "groupId",
                title: "Group Id",
                type: "text",
                width: "auto",
              },
              {
                name: "groupName",
                title: "Group Title",
                type: "text",
                width: "auto",
              },
            ],
          });
        }
        else if (action === 'user-get-encrypted-id') {
          doGrid = false;
          if (responseJson.success) {
            $('.user-get-encrypted-id-output').html('Encrypted value:<br />' + responseJson.success);
          }
          else if (responseJson.error) {
            $('.user-get-encrypted-id-output').html('Error:<br />' + responseJson.error);
          }
          else {
            $('.user-get-encrypted-id-output').html('Error:<br />unspecified error');
          }
        }

        if (doGrid) {
          JSONToCSVConvertor(
              $("#jsGrid-userManagement").jsGrid("option", "data"),
              "user",
              true
          );

          /*if($("#jsgrid-userManagement-export").length === 0) {
                      $("<div><a id='jsgrid-userManagement-export' class='export-csv'>Export to CSV</div>").insertBefore("#jsGrid-userManagement");

                      document.querySelector('#jsgrid-userManagement-export').addEventListener('click', function() {
                          JSONToCSVConvertor($("#jsGrid-userManagement").jsGrid("option", "data"), "user", true);
                      });
                  }*/

          currentGrid.jsGrid("sort", 0);
        }

        hideAdminToolsModal();
      }
    };

    const groupAction = async (form) => {
      clearAll();

      const action = $('input[name=action]:checked', form).val();
      whichbutton = action;

      let valid = false;
      valid = checkGroupId();

      if (valid) {
        showAdminToolsModal();

        const formBody = new FormData();
        formBody.append("groupid", form.querySelector("#groupid").value);
        formBody.append("action", action);

        const response = await fetch("/conf/caf/services/utils", {
          method: "POST",
          body: formBody,
        });
        const responseJson = await response.json();

        currentGrid = $("#jsGrid-groupManagement");

        currentGrid.jsGrid({
          width: "100%",

          inserting: false,
          editing: false,
          sorting: true,
          paging: false,

          data: responseJson.members,

          fields: [
            { name: "userid", title: "User Id", type: "text", width: "auto" },
            {
              name: "firstname",
              title: "First Name",
              type: "text",
              width: "auto",
            },
            {
              name: "lastname",
              title: "Last Name",
              type: "text",
              width: "auto",
            },
            {
              name: "companyname",
              title: "Company Name",
              type: "text",
              width: "auto",
            },
            {
              name: "country",
              title: "Country",
              type: "text",
              width: "auto",
            },
          ],
        });

        JSONToCSVConvertor(
            $("#jsGrid-groupManagement").jsGrid("option", "data"),
            "user",
            true
        );

        /*if ($("#jsgrid-groupManagement-export").length === 0) {
                    $("<div><a id='jsgrid-groupManagement-export' class='export-csv'>Export to CSV</div>").insertBefore("#jsGrid-groupManagement");

                    document.querySelector('#jsgrid-groupManagement-export').addEventListener('click', function () {
                        JSONToCSVConvertor($("#jsGrid-groupManagement").jsGrid("option", "data"), "user", true);
                    });
                }*/

        currentGrid.jsGrid("sort", 0);

        hideAdminToolsModal();
      }
    };

    // azure management form listener
    document
        .querySelector("#form-azure-user-management")
        .addEventListener("submit", async function (e) {
          e.preventDefault();
          await azureAction(this);
        });

    // folder management form listener
    document
        .querySelector("#form-path-management")
        .addEventListener("submit", async function (e) {
          e.preventDefault();
          await pathAction(this);
        });

    // user management form listener
    document
        .querySelector("#form-user-management")
        .addEventListener("submit", async function (e) {
          e.preventDefault();
          await userAction(this);
        });

    // group management form listener
    document
        .querySelector("#form-group-management")
        .addEventListener("submit", async function (e) {
          e.preventDefault();
          await groupAction(this);
        });

    function checkFirstName() {
      const input = document.querySelector(".firstname"),
          error = document.querySelector(".error-firstname");

      if (input.value === "") {
        error.classList.remove("hidden");
        return false;
      }
      error.classList.add("hidden");
      return true;
    }

    function checkLastName() {
      const input = document.querySelector(".lastname"),
          error = document.querySelector(".error-lastname");
      if (input.value === "") {
        error.classList.remove("hidden");
        return false;
      }

      error.classList.add("hidden");
      return true;
    }

    function checkPath() {
      const input = document.querySelector(".path"),
          error = document.querySelector(".error-path");

      if (input.value === "") {
        error.classList.remove("hidden");
        return false;
      }
      error.classList.add("hidden");
      return true;
    }

    function checkUserId() {
      const input = document.querySelector(".userid"),
          error = document.querySelector(".error-userid");

      if (input.value === "") {
        error.classList.remove("hidden");
        return false;
      }
      error.classList.add("hidden");
      return true;
    }

    function checkGroupId() {
      const input = document.querySelector(".groupid"),
          error = document.querySelector(".error-groupid");

      if (input.value === "") {
        error.classList.remove("hidden");
        return false;
      }
      error.classList.add("hidden");
      return true;
    }

    function JSONToCSVConvertor(JSONData, whichform, ShowLabels) {
      //If JSONData is not an object then JSON.parse will parse the JSON string in an Object
      let arrData =
          typeof JSONData != "object" ? JSON.parse(JSONData) : JSONData;
      let CSV = "";
      //This condition will generate the Label/Header
      if (ShowLabels) {
        let labelRow = "";
        //This loop will extract the label from 1st index of on array
        for (let index in arrData[0]) {
          //Now convert each value to string and comma-seprated
          labelRow += index + ",";
        }
        labelRow = labelRow.slice(0, -1);
        //append Label row with line break
        CSV += labelRow + "\r\n";
      }
      //1st loop is to extract each row
      for (let i = 0; i < arrData.length; i++) {
        let row = "";
        //2nd loop will extract each column and convert it in string comma-separated
        for (let index in arrData[i]) {
          row += '"' + arrData[i][index] + '",';
        }
        row.slice(0, row.length - 1);
        //add a line break after each row
        CSV += row + "\r\n";
      }
      if (CSV === "") {
        alert("Invalid data");
        return;
      }

      // set filename
      let fileName = "";
      fileName = whichbutton;

      if (whichform === "path") {
        fileName +=
            "_" +
            $("#path")
                .val()
                .replaceAll("/content/dam/caf/en/", "")
                .replaceAll("/", "-");

        if ($("#path-startdate").val() !== "") {
          fileName +=
              "_start-" + $("#path-startdate").val().replaceAll("/", "-");
        }

        if ($("#path-enddate").val() !== "") {
          fileName += "_end-" + $("#path-enddate").val().replaceAll("/", "-");
        }
      } else if (whichform === "user") {
        fileName += "_" + $("#userid").val();

        if ($("#user-startdate").val() !== "") {
          fileName +=
              "_start-" + $("#user-startdate").val().replaceAll("/", "-");
        }

        if ($("#user-enddate").val() !== "") {
          fileName += "_end-" + $("#user-enddate").val().replaceAll("/", "-");
        }
      }

      //Initialize file format, csv or xls
      let link = document.createElement("a");
      link.href = URL.createObjectURL(
          new Blob([CSV], { type: "application/octet-stream" })
      ); //added to fix network error problem in chrome
      //set the visibility hidden so it will not affect on your web-layout
      link.style = "visibility:hidden";
      link.download = fileName + ".csv";
      //this part will append the anchor tag and remove it after automatic click
      document.body.appendChild(link);
      link.click();
    }
  })();

  function clearAll() {
    $(".submitted").empty();

    $("#jsGrid-pathManagement-export").remove();
    $("#jsGrid-userManagement-export").remove();
    $("#jsGrid-pathManagement").children().remove();
    $("#jsGrid-userManagement").children().remove();

    $('.user-get-encrypted-id-output').text('');
  }

  function getAdminToolPhrases() {
    return [
      'Processing',
      'Gathering data',
      'Preparing export',
      'Please wait'
    ];
  }

  function showAdminToolsModal() {
    showCAFLoader(phrases, '.modals .login-form');
  }

  function hideAdminToolsModal() {
    hideCAFLoader('.modals .login-form');
  }
  
  hideCAFLoader();
});
