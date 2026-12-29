package lab.basics.books;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Thứ client được phép gửi lên. Không có id: id do database cấp. */
public record NewBook(@NotBlank @Size(max = 200) String title, @PositiveOrZero long price) {}
