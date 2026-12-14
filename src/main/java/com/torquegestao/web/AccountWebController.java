package com.torquegestao.web;

import com.torquegestao.exception.AppException;
import com.torquegestao.security.AppUserDetails;
import com.torquegestao.service.UserService;
import com.torquegestao.web.form.PasswordChangeForm;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Conta do próprio usuário (qualquer perfil autenticado). */
@Controller
@RequestMapping("/account")
public class AccountWebController {

    private final UserService users;

    public AccountWebController(UserService users) {
        this.users = users;
    }

    @GetMapping("/password")
    public String form(Model model) {
        model.addAttribute("form", new PasswordChangeForm());
        return "account/password";
    }

    @PostMapping("/password")
    public String change(
            @Valid @ModelAttribute("form") PasswordChangeForm form,
            BindingResult errors,
            @AuthenticationPrincipal AppUserDetails user,
            RedirectAttributes flash) {
        if (!errors.hasErrors() && !form.getNewPassword().equals(form.getConfirmPassword())) {
            errors.rejectValue("confirmPassword", "mismatch", "A confirmação não confere com a nova senha");
        }
        if (!errors.hasErrors()) {
            try {
                users.changeOwnPassword(user.getId(), form.getCurrentPassword(), form.getNewPassword());
                flash.addFlashAttribute("success", "Senha alterada com sucesso");
                return "redirect:/";
            } catch (AppException ex) {
                errors.reject("business", ex.getMessage());
            }
        }
        return "account/password";
    }
}
