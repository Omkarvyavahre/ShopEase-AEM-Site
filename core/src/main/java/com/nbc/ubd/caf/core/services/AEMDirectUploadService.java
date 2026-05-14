package com.nbc.ubd.caf.core.services;

import com.day.cq.replication.ReplicationException;

import javax.jcr.Session;
import java.io.IOException;
import java.io.InputStream;

public interface AEMDirectUploadService {

    String UploadAsset(InputStream is,
                       String damPathAndFileName,
                       boolean replicate,
                       Session jcrSession) throws IOException, ReplicationException;
}
