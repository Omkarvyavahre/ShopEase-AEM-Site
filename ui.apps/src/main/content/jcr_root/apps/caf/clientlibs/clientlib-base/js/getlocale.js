function cafGetLocale() {
    return Granite.I18n.getLocale()
        ? Granite.I18n.getLocale().toLowerCase().replace("-", "_")
        : 'en';
}
