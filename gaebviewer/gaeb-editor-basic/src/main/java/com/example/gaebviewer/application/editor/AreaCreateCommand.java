package com.example.gaebviewer.application.editor;

import com.example.gaebviewer.domain.GaebAreaData;

public record AreaCreateCommand(String number, String label, GaebAreaData data) {
}
