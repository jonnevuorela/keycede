package dev.jonnevuorela.keycede;

/** One remote button remapped to one app. */
public final class Mapping {
    public final int keyCode;
    public final String component;
    public final String packageName;
    public final String appLabel;

    public Mapping(int keyCode, String component, String packageName, String appLabel) {
        this.keyCode = keyCode;
        this.component = component;
        this.packageName = packageName;
        this.appLabel = appLabel;
    }
}
