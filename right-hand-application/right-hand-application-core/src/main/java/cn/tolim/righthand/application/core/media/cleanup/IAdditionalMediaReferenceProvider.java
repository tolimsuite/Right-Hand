package cn.tolim.righthand.application.core.media.cleanup;

import java.util.Collection;
import java.util.Set;

public interface IAdditionalMediaReferenceProvider {
    Set<String> findReferenced(Collection<String> candidates);
}
