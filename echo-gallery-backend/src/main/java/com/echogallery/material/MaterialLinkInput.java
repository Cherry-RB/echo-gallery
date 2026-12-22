package com.echogallery.material;

import jakarta.validation.constraints.Size;

public record MaterialLinkInput(@Size(max = 2048) String url,
        @Size(max = 255) String label, @Size(max = 2000) String note) implements com.echogallery.common.RejectRetiredCardFields {}
