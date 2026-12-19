package cn.tolim.righthand.communal.image;

public record DetectedObject(String label, int confidence, PixelBox box) {}
