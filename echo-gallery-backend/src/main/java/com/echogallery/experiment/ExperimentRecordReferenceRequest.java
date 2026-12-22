package com.echogallery.experiment;

import jakarta.validation.constraints.Size;

public record ExperimentRecordReferenceRequest(
        Long id,
        @Size(max = 2048) String url,
        @Size(max = 255) String label,
        @Size(max = 2000) String note) implements com.echogallery.common.RejectRetiredCardFields {
    public com.echogallery.material.MaterialLinkInput material() {
        return new com.echogallery.material.MaterialLinkInput(url, label, note);
    }
}
