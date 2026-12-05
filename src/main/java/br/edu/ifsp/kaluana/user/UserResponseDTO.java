package br.edu.ifsp.kaluana.user;

import java.util.UUID;

public record UserResponseDTO(

    UUID id,
    String name,
    String email,
    String role,
    String nickname,
    String avatarColor,
    boolean emailVerified,
    String avatarUrl,
    java.time.LocalDate birthDate
){
    public static UserResponseDTO from(User user){
        return new UserResponseDTO(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole().name(),
                user.getNickname(),
                user.getAvatarColor(),
                user.isEmailVerified(),
                avatarUrl(user),
                user.getBirthDate());
    }

    /** Caminho relativo da foto com a versão (muda a cada troca, para o app não usar cache velho). */
    private static String avatarUrl(User user) {
        if (user.getAvatarPath() == null || user.getAvatarUpdatedAt() == null) {
            return null;
        }
        return "/api/users/" + user.getId() + "/avatar?v=" + user.getAvatarUpdatedAt().toInstant().toEpochMilli();
    }
}
