import {
    Sidebar,
    SidebarContent,
    SidebarFooter,
    SidebarGroup, SidebarGroupContent,
    SidebarGroupLabel,
    SidebarHeader, SidebarMenu, SidebarMenuButton, SidebarMenuItem, useSidebar,
} from "@components/shadcn/ui/sidebar.tsx";

import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger
} from "@components/shadcn/ui/dropdown-menu.tsx";
import {useAuthContext} from "@contexts/AuthContext";
import {
    Braces,
    ChevronUp,
    CircleUserRound,
    House,
    KeyRound,
    LayoutGrid,
    LogOut,
    PanelLeft,
    User2,
    Users
} from "lucide-react";
import {Link} from "react-router";
import {useState} from "react";
import {logout, registerLocalAuthentication, retrieveLocalAuthentication} from "@services/auth";
import {openAlert} from "@utils/openAlert";

export function AppSideBar() {
    const { toggleSidebar } = useSidebar()
    const {auth} = useAuthContext();
    const [isSigningOut, setIsSigningOut] = useState(false);

    async function signOut() {
        const credentials = retrieveLocalAuthentication() ?? auth;
        if (!credentials || isSigningOut)
            return;

        setIsSigningOut(true);
        try {
            await logout(credentials);
            registerLocalAuthentication(undefined);
            window.location.replace("/page");
        } catch {
            setIsSigningOut(false);
            await openAlert("Oturum kapatılamadı. Lütfen tekrar deneyin.");
        }
    }


    return <Sidebar collapsible="icon">
        <SidebarHeader>
            <SidebarMenu>
                <SidebarMenuItem>
                    <SidebarMenuButton>
                        <span className="text-3xl font-bold">emakas-IAM</span>
                    </SidebarMenuButton>
                </SidebarMenuItem>
            </SidebarMenu>
        </SidebarHeader>
        <SidebarContent>
            <SidebarGroup>
                <SidebarGroupLabel></SidebarGroupLabel>
                <SidebarGroupContent>
                    <SidebarMenu>
                        <SidebarMenuItem>
                            <SidebarMenuButton asChild>
                                <Link to={"/page/"}><House /> Home</Link>
                            </SidebarMenuButton>
                        </SidebarMenuItem>
                        <SidebarMenuItem>
                            <SidebarMenuButton asChild>
                                <Link to={"/page/teams"}><Users/> Teams</Link>
                            </SidebarMenuButton>
                        </SidebarMenuItem>
                        <SidebarMenuItem>
                            <SidebarMenuButton asChild>
                                <Link to={"/page/applications"}><LayoutGrid /> Applications</Link>
                            </SidebarMenuButton>
                        </SidebarMenuItem>
                        <SidebarMenuItem>
                            <SidebarMenuButton asChild>
                                <Link to={"/page/permissions"}><KeyRound /> Permissions</Link>
                            </SidebarMenuButton>
                        </SidebarMenuItem>
                        <SidebarMenuItem>
                            <SidebarMenuButton asChild>
                                <Link to={"/page/resources"}><Braces /> Resources</Link>
                            </SidebarMenuButton>
                        </SidebarMenuItem>
                    </SidebarMenu>
                </SidebarGroupContent>
            </SidebarGroup>
        </SidebarContent>
        <SidebarFooter>
            <SidebarMenu>
                <SidebarMenuItem>
                    <SidebarMenuButton onClick={toggleSidebar}>
                        <PanelLeft /> Collapse Sidebar
                    </SidebarMenuButton>
                </SidebarMenuItem>
                <SidebarMenuItem>
                   <DropdownMenu>
                       <DropdownMenuTrigger asChild>
                           <SidebarMenuButton>
                               <User2/> {auth!.username}
                               <ChevronUp className="ml-auto" />
                           </SidebarMenuButton>
                       </DropdownMenuTrigger>
                       <DropdownMenuContent
                           side="top"
                           className="w-[--radix-popper-anchor-width]"
                       >
                           <DropdownMenuItem asChild>
                               <Link to="/page/account"><CircleUserRound /> <span>Account</span></Link>
                           </DropdownMenuItem>
                           <DropdownMenuItem disabled={isSigningOut} onSelect={signOut}>
                               <LogOut /> <span>Sign out</span>
                           </DropdownMenuItem>
                       </DropdownMenuContent>
                   </DropdownMenu>
                </SidebarMenuItem>
            </SidebarMenu>
        </SidebarFooter>
    </Sidebar>
}