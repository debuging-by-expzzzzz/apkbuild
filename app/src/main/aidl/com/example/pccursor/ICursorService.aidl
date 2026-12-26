package com.example.pccursor;
interface ICursorService {
    String apply(String name, String resource, in ParcelFileDescriptor png, String config) = 1;
    String disable(String name) = 2;
    void destroy() = 16777114;
}
