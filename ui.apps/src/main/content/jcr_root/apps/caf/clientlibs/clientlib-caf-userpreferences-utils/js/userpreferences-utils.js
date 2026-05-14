async function getPrefsFromAzure() {
    return $.ajax({
        url: '/conf/caf/services/user-preferences',
        type: 'get',
        async: false,
        cache: false,
        success: function (response) {
            if (response != null && response !== '' && response !== 'error' && response !== undefined) {
                return response['preferences-model'];
            }
        },
        error: function (response) {
            alert(Granite.I18n.get('There was a problem getting your user preferences. Please try again at a later time.'));
            return null;
        }
    });
}

async function setPrefsInAzure(form) {
    if (!form) {
        form = $('form#caf-form-user-preferences');
    }

    const formData = form.serialize();

    await $.ajax({
        url: '/conf/caf/services/user-preferences',
        type: 'post',
        data: formData,
        async: true,
        cache: false,
        success: function (response) {
            if (response != null && response !== '' && response !== 'error' && response !== undefined) {

                //$('#circle-loader-submit').hide();
                AssetShare.Messages.show('preferences-saved');

                return response['preferences-model'];
            }
        },
        error: function (response) {
            alert(Granite.Ii8n.get('There was a problem saving your user preferences. Please try again at a later time.'));
            return null;
        }
    });
}

function adjust_theme_on_body_tag(id) {

    // requires that id has 'light' or 'dark' in the id name

    const bodyclass_light = 'light-theme-mode';
    const bodyclass_dark = 'dark-theme-mode';

    const body = $('body');
    if (id.indexOf('light') !== -1) {
        $(body).removeClass(bodyclass_dark);
        $(body).addClass(bodyclass_light);
    }
    else if (id.indexOf('dark') !== -1) {
        $(body).removeClass(bodyclass_light);
        $(body).addClass(bodyclass_dark);
    }
}