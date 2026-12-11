package com.solidariaplus.membership.smartkyconboarding.infrastructure.storage;

import org.springframework.stereotype.Component;

@Component
public class S3DocumentAdapter {

    public String presignPut(String objectKey) {
        throw new UnsupportedOperationException("S3DocumentAdapter.presignPut not implemented yet");
    }

    public String presignGet(String objectKey) {
        throw new UnsupportedOperationException("S3DocumentAdapter.presignGet not implemented yet");
    }
}
