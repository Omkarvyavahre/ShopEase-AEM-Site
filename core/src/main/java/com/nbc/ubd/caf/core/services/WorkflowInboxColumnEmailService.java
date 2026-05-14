package com.nbc.ubd.caf.core.services;

import com.adobe.cq.inbox.ui.InboxItem;
import com.adobe.cq.inbox.ui.column.Column;
import com.adobe.cq.inbox.ui.column.provider.ColumnProvider;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.osgi.service.component.annotations.Component;

import java.util.Map;

@Component(service = ColumnProvider.class, immediate = true)
public class WorkflowInboxColumnEmailService implements ColumnProvider {
    @Override
    public Column getColumn() {
        return new Column("registrationFor", "Registration For", String.class.getName());
    }

    private Object getEmailAddress(InboxItem inboxItem) {
        Object emailAddress = null;

        Map metaDataMap = inboxItem.getWorkflowMetadata();
        if (null != metaDataMap) {
            if (metaDataMap.containsKey(CAFConstants.EMAIL)) {
                emailAddress = metaDataMap.get(CAFConstants.EMAIL);
            }
        }

        return emailAddress;
    }

    @Override
    public Object getValue(InboxItem inboxItem) {
        return getEmailAddress(inboxItem);
    }
}