package com.bigdata.training.terminal;

import com.bigdata.training.common.Result;
import com.bigdata.training.common.SecurityUtils;
import com.bigdata.training.vo.TerminalNodeVO;
import com.bigdata.training.vo.TicketVO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import javax.validation.constraints.NotNull;
import java.util.List;

@RestController
@RequestMapping("/api/terminal")
@PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
public class TerminalController {

    private final TerminalService terminalService;

    public TerminalController(TerminalService terminalService) {
        this.terminalService = terminalService;
    }

    @GetMapping("/nodes")
    public Result<List<TerminalNodeVO>> nodes() {
        return Result.success(terminalService.accessibleNodes(SecurityUtils.currentUser()));
    }

    @PostMapping("/ticket")
    public Result<TicketVO> ticket(@Valid @RequestBody TicketRequest request) {
        return Result.success(terminalService.ticket(SecurityUtils.currentUser(), request.getNodeId()));
    }

    public static class TicketRequest {
        @NotNull(message = "节点 ID 不能为空")
        private Long nodeId;

        public Long getNodeId() {
            return nodeId;
        }

        public void setNodeId(Long nodeId) {
            this.nodeId = nodeId;
        }
    }
}
