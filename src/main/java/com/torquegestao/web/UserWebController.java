package com.torquegestao.web;

import com.torquegestao.domain.Role;
import com.torquegestao.dto.CreateUserRequest;
import com.torquegestao.dto.UserResponse;
import com.torquegestao.exception.AppException;
import com.torquegestao.security.Access;
import com.torquegestao.security.AppUserDetails;
import com.torquegestao.service.AuthService;
import com.torquegestao.service.UserService;
import com.torquegestao.web.form.ResetPasswordForm;
import com.torquegestao.web.form.UserForm;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Gestão de usuários (somente ADMIN). */
@Controller
@RequestMapping("/users")
public class UserWebController {

    private final UserService users;
    private final AuthService auth;

    public UserWebController(UserService users, AuthService auth) {
        this.users = users;
        this.auth = auth;
    }

    @GetMapping
    @PreAuthorize(Access.ADMIN_ONLY)
    public String list(@AuthenticationPrincipal AppUserDetails actor, Model model) {
        model.addAttribute("users", users.list());
        model.addAttribute("currentUserId", actor.getId());
        return "users/list";
    }

    @GetMapping("/new")
    @PreAuthorize(Access.ADMIN_ONLY)
    public String create(Model model) {
        UserForm form = new UserForm();
        form.setRole(Role.RECEPTIONIST);
        model.addAttribute("form", form);
        return formView(model, null, null);
    }

    @GetMapping("/{id}/edit")
    @PreAuthorize(Access.ADMIN_ONLY)
    public String edit(@PathVariable UUID id, Model model) {
        UserResponse user = users.get(id);
        UserForm form = new UserForm();
        form.setName(user.name());
        form.setRole(user.role());
        model.addAttribute("form", form);
        return formView(model, id, user);
    }

    @PostMapping
    @PreAuthorize(Access.ADMIN_ONLY)
    public String save(
            @Valid @ModelAttribute("form") UserForm form,
            BindingResult errors,
            Model model,
            RedirectAttributes flash) {
        if (form.getEmail() == null || form.getEmail().isBlank()) {
            errors.rejectValue("email", "required", "Email é obrigatório");
        }
        if (form.getPassword() == null || form.getPassword().isBlank()) {
            errors.rejectValue("password", "required", "Senha é obrigatória");
        }
        if (errors.hasErrors()) {
            return formView(model, null, null);
        }
        try {
            auth.createUserByAdmin(new CreateUserRequest(
                    form.getName().trim(), form.getEmail().trim(), form.getPassword(), form.getRole()));
        } catch (AppException | DataIntegrityViolationException ex) {
            errors.reject("business", ClientWebController.messageOf(ex));
            return formView(model, null, null);
        }
        flash.addFlashAttribute("success", "Usuário criado com sucesso");
        return "redirect:/users";
    }

    @PostMapping("/{id}")
    @PreAuthorize(Access.ADMIN_ONLY)
    public String update(
            @PathVariable UUID id,
            @Valid @ModelAttribute("form") UserForm form,
            BindingResult errors,
            @AuthenticationPrincipal AppUserDetails actor,
            Model model,
            RedirectAttributes flash) {
        if (errors.hasErrors()) {
            return formView(model, id, users.get(id));
        }
        try {
            users.update(id, form.getName(), form.getRole(), actor.getId());
        } catch (AppException | DataIntegrityViolationException ex) {
            errors.reject("business", ClientWebController.messageOf(ex));
            return formView(model, id, users.get(id));
        }
        flash.addFlashAttribute("success", "Usuário atualizado com sucesso");
        return "redirect:/users";
    }

    @PostMapping("/{id}/status")
    @PreAuthorize(Access.ADMIN_ONLY)
    public String toggleStatus(
            @PathVariable UUID id, @AuthenticationPrincipal AppUserDetails actor, RedirectAttributes flash) {
        boolean nowActive = !users.get(id).active();
        users.setActive(id, nowActive, actor.getId());
        flash.addFlashAttribute("success", nowActive ? "Conta reativada" : "Conta desativada");
        return "redirect:/users";
    }

    @GetMapping("/{id}/password")
    @PreAuthorize(Access.ADMIN_ONLY)
    public String resetForm(@PathVariable UUID id, Model model) {
        model.addAttribute("form", new ResetPasswordForm());
        model.addAttribute("target", users.get(id));
        return "users/reset-password";
    }

    @PostMapping("/{id}/password")
    @PreAuthorize(Access.ADMIN_ONLY)
    public String reset(
            @PathVariable UUID id,
            @Valid @ModelAttribute("form") ResetPasswordForm form,
            BindingResult errors,
            Model model,
            RedirectAttributes flash) {
        if (!errors.hasErrors() && !form.getNewPassword().equals(form.getConfirmPassword())) {
            errors.rejectValue("confirmPassword", "mismatch", "A confirmação não confere com a nova senha");
        }
        if (!errors.hasErrors()) {
            try {
                users.resetPassword(id, form.getNewPassword());
                flash.addFlashAttribute("success", "Senha redefinida. O usuário precisará entrar novamente");
                return "redirect:/users";
            } catch (AppException ex) {
                errors.reject("business", ex.getMessage());
            }
        }
        model.addAttribute("target", users.get(id));
        return "users/reset-password";
    }

    private static String formView(Model model, UUID id, UserResponse target) {
        model.addAttribute("editingId", id);
        model.addAttribute("target", target);
        model.addAttribute("roles", Role.values());
        return "users/form";
    }
}
