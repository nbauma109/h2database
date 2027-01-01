/*
 * Copyright 2004-2026 H2 Group. Multiple-Licensed under the MPL 2.0,
 * and the EPL 1.0 (https://h2database.com/html/license.html).
 * Initial Developer: H2 Group
 */
package org.h2.util;

import java.io.ObjectInputStream;
import java.lang.reflect.Method;

/**
 * Applies the h2.allowedClasses filter to an object stream on Java 8u121 and
 * later (sun.misc.ObjectInputFilter) and on Java 9 and later
 * (java.io.ObjectInputFilter). If neither is available, an exception is thrown,
 * so objects are never deserialized without the filter.
 */
public final class DeserializationFilter {

    /**
     * Install the filter.
     *
     * @param is the stream
     * @param pattern the filter pattern
     * @throws ReflectiveOperationException if the filter can't be installed
     */
    public static void apply(ObjectInputStream is, String pattern) throws ReflectiveOperationException {
        Class<?> filterClass, configClass;
        boolean java9;
        try {
            filterClass = Class.forName("java.io.ObjectInputFilter");
            configClass = Class.forName("java.io.ObjectInputFilter$Config");
            java9 = true;
        } catch (ClassNotFoundException e) {
            filterClass = Class.forName("sun.misc.ObjectInputFilter");
            configClass = Class.forName("sun.misc.ObjectInputFilter$Config");
            java9 = false;
        }
        Object filter = configClass.getMethod("createFilter", String.class).invoke(null, pattern);
        if (java9) {
            Method m = ObjectInputStream.class.getMethod("setObjectInputFilter", filterClass);
            m.invoke(is, filter);
        } else {
            configClass.getMethod("setObjectInputFilter", ObjectInputStream.class, filterClass)
                    .invoke(null, is, filter);
        }
    }

    private DeserializationFilter() {
    }

}
