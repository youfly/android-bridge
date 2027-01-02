package com.youfly.androidbridge.aidl;
interface IShellService {
    int exec(in String[] argv);
    void destroy();
}
