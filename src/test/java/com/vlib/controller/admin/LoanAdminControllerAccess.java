package com.vlib.controller.admin;

/** Cho phép test gọi hàm package-private LoanAdminController.safeBack. */
public final class LoanAdminControllerAccess {
    private LoanAdminControllerAccess() { }
    public static String safeBack(String back) { return LoanAdminController.safeBack(back); }
}
